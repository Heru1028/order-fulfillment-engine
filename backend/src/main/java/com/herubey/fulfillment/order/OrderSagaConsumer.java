package com.herubey.fulfillment.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.herubey.fulfillment.events.DomainEvents.InventoryResultEvent;
import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import com.herubey.fulfillment.events.DomainEvents.ShipmentDispatchedEvent;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.idempotency.IdempotencyService;
import com.herubey.fulfillment.stream.EventStreamService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderSagaConsumer {

    public static final String CONSUMER_GROUP = "order-saga-service";

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final IdempotencyService idempotencyService;
    private final EventStreamService eventStreamService;

    @KafkaListener(topics = KafkaTopics.INVENTORY_EVENTS, groupId = CONSUMER_GROUP)
    @Transactional
    public void onInventoryResult(String message) throws Exception {
        InventoryResultEvent event = objectMapper.readValue(message, InventoryResultEvent.class);
        String eventId = event.eventId().toString();
        if (idempotencyService.alreadyProcessed(eventId, CONSUMER_GROUP)) {
            return;
        }

        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Order {} not found for inventory event", event.orderId());
            return;
        }

        if ("INVENTORY_RESERVED".equals(event.eventType())) {
            if (order.getStatus() == OrderStatus.PENDING) {
                order.setStatus(OrderStatus.INVENTORY_RESERVED);
                order.setUpdatedAt(Instant.now());
                orderRepository.save(order);
            }
            orderService.recordTimeline(order.getId(), "INVENTORY_RESERVED", "INVENTORY",
                    "Warehouse " + event.warehouseCode() + " reserved stock");
        } else {
            order.setStatus(OrderStatus.CANCELLED);
            order.setFailureReason(event.reason());
            order.setUpdatedAt(Instant.now());
            orderRepository.save(order);
            orderService.recordTimeline(order.getId(), "INVENTORY_REJECTED", "COMPENSATION",
                    "Order compensated/cancelled: " + event.reason());
        }

        idempotencyService.markProcessed(eventId, CONSUMER_GROUP);
    }

    @KafkaListener(topics = KafkaTopics.SHIPPING_EVENTS, groupId = CONSUMER_GROUP)
    @Transactional
    public void onShipmentDispatched(String message) throws Exception {
        ShipmentDispatchedEvent event = objectMapper.readValue(message, ShipmentDispatchedEvent.class);
        String eventId = event.eventId().toString();
        if (idempotencyService.alreadyProcessed(eventId, CONSUMER_GROUP)) {
            return;
        }

        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }

        order.setStatus(OrderStatus.COMPLETED);
        order.setUpdatedAt(Instant.now());
        orderRepository.save(order);

        orderService.recordTimeline(order.getId(), "SHIPMENT_DISPATCHED", "SHIPPING",
                "Dispatched via " + event.carrier() + " (" + event.trackingNumber() + ")");
        orderService.recordTimeline(order.getId(), "ORDER_COMPLETED", "COMPLETE",
                "Order saga completed end-to-end");

        idempotencyService.markProcessed(eventId, CONSUMER_GROUP);

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                KafkaTopics.SHIPPING_EVENTS,
                "ORDER_COMPLETED",
                order.getId().toString(),
                "Order fulfilled for " + order.getCustomerName() + " (" + event.trackingNumber() + ")",
                "SUCCESS",
                Instant.now()
        ));
    }
}

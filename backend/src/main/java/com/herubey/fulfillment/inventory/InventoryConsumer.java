package com.herubey.fulfillment.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.herubey.fulfillment.events.DomainEvents.InventoryResultEvent;
import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import com.herubey.fulfillment.events.DomainEvents.OrderCreatedEvent;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.idempotency.IdempotencyService;
import com.herubey.fulfillment.inventory.InventoryService.ReservationOutcome;
import com.herubey.fulfillment.outbox.OutboxService;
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
public class InventoryConsumer {

    public static final String CONSUMER_GROUP = "inventory-service";

    private final ObjectMapper objectMapper;
    private final IdempotencyService idempotencyService;
    private final InventoryService inventoryService;
    private final OutboxService outboxService;
    private final EventStreamService eventStreamService;

    @KafkaListener(topics = KafkaTopics.ORDERS_CREATED, groupId = CONSUMER_GROUP)
    @Transactional
    public void onOrderCreated(String message) throws Exception {
        OrderCreatedEvent event = objectMapper.readValue(message, OrderCreatedEvent.class);
        String eventId = event.eventId().toString();

        if (idempotencyService.alreadyProcessed(eventId, CONSUMER_GROUP)) {
            log.info("Skipping duplicate OrderCreatedEvent {} for order {}", eventId, event.orderId());
            return;
        }

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                KafkaTopics.ORDERS_CREATED,
                "ORDER_CREATED",
                event.orderId().toString(),
                "Order received for " + event.customerName() + " ($" + event.totalAmount() + ")",
                "INFO",
                Instant.now()
        ));

        ReservationOutcome outcome = inventoryService.reserveWithRetry(event.items());
        String resultType = outcome.reserved() ? "INVENTORY_RESERVED" : "INVENTORY_REJECTED";

        InventoryResultEvent resultEvent = new InventoryResultEvent(
                UUID.randomUUID(),
                event.orderId(),
                resultType,
                outcome.warehouseCode(),
                outcome.reason(),
                Instant.now()
        );

        outboxService.enqueue("ORDER", event.orderId().toString(), KafkaTopics.INVENTORY_EVENTS, resultType, resultEvent);
        idempotencyService.markProcessed(eventId, CONSUMER_GROUP);

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                KafkaTopics.INVENTORY_EVENTS,
                resultType,
                event.orderId().toString(),
                outcome.reserved()
                        ? "Stock reserved at " + outcome.warehouseCode()
                        : "Stock rejected: " + outcome.reason(),
                outcome.reserved() ? "SUCCESS" : "WARNING",
                Instant.now()
        ));
    }
}

package com.herubey.fulfillment.shipping;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.herubey.fulfillment.events.DomainEvents.InventoryResultEvent;
import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import com.herubey.fulfillment.events.DomainEvents.ShipmentDispatchedEvent;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.idempotency.IdempotencyService;
import com.herubey.fulfillment.outbox.OutboxService;
import com.herubey.fulfillment.stream.EventStreamService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShippingConsumer {

    public static final String CONSUMER_GROUP = "shipping-service";
    private static final List<String> CARRIERS = List.of("FedEx Freight", "UPS Supply Chain", "DHL Express");

    private final ObjectMapper objectMapper;
    private final IdempotencyService idempotencyService;
    private final ShipmentRepository shipmentRepository;
    private final FaultSimulationState faultSimulationState;
    private final OutboxService outboxService;
    private final EventStreamService eventStreamService;

    @KafkaListener(topics = KafkaTopics.INVENTORY_EVENTS, groupId = CONSUMER_GROUP)
    @Transactional
    public void onInventoryEvent(String message) throws Exception {
        InventoryResultEvent event = objectMapper.readValue(message, InventoryResultEvent.class);
        if (!"INVENTORY_RESERVED".equals(event.eventType())) {
            return;
        }

        String eventId = event.eventId().toString();
        if (idempotencyService.alreadyProcessed(eventId, CONSUMER_GROUP)) {
            log.info("Skipping duplicate InventoryResultEvent {} for order {}", eventId, event.orderId());
            return;
        }

        if (faultSimulationState.isCarrierOutageEnabled()) {
            log.warn("Simulated Carrier API Outage active — failing shipment dispatch for order {}", event.orderId());
            throw new IllegalStateException("Simulated Carrier API 503 Outage: unable to generate shipping label for order " + event.orderId());
        }

        // Prevent duplicate shipment if replayed after partial state
        if (shipmentRepository.findByOrderId(event.orderId()).isPresent()) {
            idempotencyService.markProcessed(eventId, CONSUMER_GROUP);
            return;
        }

        String carrier = CARRIERS.get(ThreadLocalRandom.current().nextInt(CARRIERS.size()));
        String trackingNumber = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Shipment shipment = shipmentRepository.save(Shipment.builder()
                .id(UUID.randomUUID())
                .orderId(event.orderId())
                .trackingNumber(trackingNumber)
                .carrier(carrier)
                .warehouseCode(event.warehouseCode())
                .status("DISPATCHED")
                .dispatchedAt(Instant.now())
                .build());

        ShipmentDispatchedEvent dispatchedEvent = new ShipmentDispatchedEvent(
                UUID.randomUUID(),
                event.orderId(),
                shipment.getId(),
                trackingNumber,
                carrier,
                event.warehouseCode(),
                Instant.now()
        );

        outboxService.enqueue("ORDER", event.orderId().toString(), KafkaTopics.SHIPPING_EVENTS, "SHIPMENT_DISPATCHED", dispatchedEvent);
        idempotencyService.markProcessed(eventId, CONSUMER_GROUP);

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                KafkaTopics.SHIPPING_EVENTS,
                "SHIPMENT_DISPATCHED",
                event.orderId().toString(),
                "Dispatched via " + carrier + " (" + trackingNumber + ")",
                "SUCCESS",
                Instant.now()
        ));
    }
}

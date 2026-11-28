package com.herubey.fulfillment.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DomainEvents {

    private DomainEvents() {}

    public record OrderLineItemPayload(
            UUID productId,
            String sku,
            String productName,
            int quantity,
            BigDecimal unitPrice
    ) {}

    public record OrderCreatedEvent(
            UUID eventId,
            UUID orderId,
            String customerName,
            String customerEmail,
            String shippingCity,
            BigDecimal totalAmount,
            List<OrderLineItemPayload> items,
            Instant occurredAt
    ) {}

    public record InventoryResultEvent(
            UUID eventId,
            UUID orderId,
            String eventType, // INVENTORY_RESERVED or INVENTORY_REJECTED
            String warehouseCode,
            String reason,
            Instant occurredAt
    ) {}

    public record ShipmentDispatchedEvent(
            UUID eventId,
            UUID orderId,
            UUID shipmentId,
            String trackingNumber,
            String carrier,
            String warehouseCode,
            Instant occurredAt
    ) {}

    public record LiveStreamEvent(
            String id,
            String topic,
            String eventType,
            String aggregateId,
            String summary,
            String severity, // INFO, SUCCESS, WARNING, ERROR
            Instant timestamp
    ) {}
}

package com.herubey.fulfillment.order;

import com.herubey.fulfillment.events.DomainEvents.OrderCreatedEvent;
import com.herubey.fulfillment.events.DomainEvents.OrderLineItemPayload;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.inventory.Product;
import com.herubey.fulfillment.inventory.ProductRepository;
import com.herubey.fulfillment.outbox.OutboxService;
import com.herubey.fulfillment.shipping.Shipment;
import com.herubey.fulfillment.shipping.ShipmentRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderTimelineRepository timelineRepository;
    private final ProductRepository productRepository;
    private final ShipmentRepository shipmentRepository;
    private final OutboxService outboxService;

    public record CreateOrderItemRequest(UUID productId, int quantity) {}

    public record CreateOrderRequest(
            String customerName,
            String customerEmail,
            String shippingCity,
            List<CreateOrderItemRequest> items
    ) {}

    public record OrderDetailResponse(
            Order order,
            List<OrderTimelineEntry> timeline,
            Shipment shipment
    ) {}

    @Transactional
    public Order createOrder(CreateOrderRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<Order> existing = orderRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item");
        }

        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();
        Order order = Order.builder()
                .id(orderId)
                .idempotencyKey(idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey.trim() : null)
                .customerName(request.customerName())
                .customerEmail(request.customerEmail())
                .shippingCity(request.shippingCity())
                .status(OrderStatus.PENDING)
                .totalAmount(BigDecimal.ZERO)
                .createdAt(now)
                .updatedAt(now)
                .items(new ArrayList<>())
                .build();

        BigDecimal total = BigDecimal.ZERO;
        List<OrderLineItemPayload> payloadItems = new ArrayList<>();

        for (CreateOrderItemRequest itemReq : request.items()) {
            if (itemReq.quantity() <= 0) {
                throw new IllegalArgumentException("Item quantity must be positive");
            }
            Product product = productRepository.findById(itemReq.productId())
                    .orElseThrow(() -> new EntityNotFoundException("Product not found: " + itemReq.productId()));

            OrderItem item = OrderItem.builder()
                    .id(UUID.randomUUID())
                    .order(order)
                    .productId(product.getId())
                    .sku(product.getSku())
                    .productName(product.getName())
                    .quantity(itemReq.quantity())
                    .unitPrice(product.getUnitPrice())
                    .build();
            order.getItems().add(item);

            total = total.add(product.getUnitPrice().multiply(BigDecimal.valueOf(itemReq.quantity())));
            payloadItems.add(new OrderLineItemPayload(
                    product.getId(),
                    product.getSku(),
                    product.getName(),
                    itemReq.quantity(),
                    product.getUnitPrice()
            ));
        }

        order.setTotalAmount(total);
        Order saved = orderRepository.save(order);

        recordTimeline(orderId, "ORDER_CREATED", "ORDER", "Order accepted and queued in Transactional Outbox");

        OrderCreatedEvent event = new OrderCreatedEvent(
                UUID.randomUUID(),
                orderId,
                saved.getCustomerName(),
                saved.getCustomerEmail(),
                saved.getShippingCity(),
                saved.getTotalAmount(),
                payloadItems,
                now
        );
        outboxService.enqueue("ORDER", orderId.toString(), KafkaTopics.ORDERS_CREATED, "ORDER_CREATED", event);

        return saved;
    }

    @Transactional(readOnly = true)
    public List<Order> listOrders(OrderStatus status, int limit) {
        int clampedLimit = Math.min(Math.max(limit, 1), 200);
        if (status != null) {
            return orderRepository.findByStatusOrderByCreatedAtDesc(status, PageRequest.of(0, clampedLimit));
        }
        return orderRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, clampedLimit));
    }

    @Transactional(readOnly = true)
    public OrderDetailResponse getOrderDetail(UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + orderId));
        List<OrderTimelineEntry> timeline = timelineRepository.findByOrderIdOrderByOccurredAtAsc(orderId);
        Shipment shipment = shipmentRepository.findByOrderId(orderId).orElse(null);
        return new OrderDetailResponse(order, timeline, shipment);
    }

    @Transactional
    public void recordTimeline(UUID orderId, String eventType, String stage, String message) {
        timelineRepository.save(OrderTimelineEntry.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .eventType(eventType)
                .stage(stage)
                .message(message)
                .occurredAt(Instant.now())
                .build());
    }
}

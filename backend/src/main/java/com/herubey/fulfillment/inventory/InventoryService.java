package com.herubey.fulfillment.inventory;

import com.herubey.fulfillment.events.DomainEvents.OrderLineItemPayload;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<Product> listProducts() {
        return productRepository.findAllByOrderBySkuAsc();
    }

    @Transactional
    public Product restock(UUID productId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Restock quantity must be positive");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Product not found: " + productId));
        product.setAvailableQty(product.getAvailableQty() + quantity);
        product.setUpdatedAt(Instant.now());
        return productRepository.save(product);
    }

    public record ReservationOutcome(boolean reserved, String warehouseCode, String reason) {}

    /**
     * Attempts to reserve all line items atomically using JPA @Version optimistic locking.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReservationOutcome tryReserve(List<OrderLineItemPayload> items) {
        // Deterministic ordering by productId avoids lock contention order issues
        List<OrderLineItemPayload> sorted = items.stream()
                .sorted(Comparator.comparing(OrderLineItemPayload::productId))
                .toList();

        String primaryWarehouse = "WH-US-EAST";
        for (OrderLineItemPayload item : sorted) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new EntityNotFoundException("Product not found: " + item.productId()));
            primaryWarehouse = product.getWarehouseCode();
            if (product.getAvailableQty() < item.quantity()) {
                return new ReservationOutcome(
                        false,
                        primaryWarehouse,
                        String.format("Insufficient stock for %s (requested %d, available %d)",
                                product.getSku(), item.quantity(), product.getAvailableQty())
                );
            }
        }

        for (OrderLineItemPayload item : sorted) {
            Product product = productRepository.findById(item.productId()).orElseThrow();
            product.setAvailableQty(product.getAvailableQty() - item.quantity());
            product.setReservedQty(product.getReservedQty() + item.quantity());
            product.setUpdatedAt(Instant.now());
            productRepository.saveAndFlush(product);
        }
        return new ReservationOutcome(true, primaryWarehouse, "All line items reserved");
    }

    public ReservationOutcome reserveWithRetry(List<OrderLineItemPayload> items) {
        int maxRetries = 4;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return tryReserve(items);
            } catch (ObjectOptimisticLockingFailureException ex) {
                log.warn("Optimistic lock conflict reserving inventory (attempt {}/{})", attempt, maxRetries);
                if (attempt == maxRetries) {
                    return new ReservationOutcome(false, "WH-US-EAST",
                            "High contention optimistic lock conflict after " + maxRetries + " retries");
                }
            }
        }
        return new ReservationOutcome(false, "WH-US-EAST", "Unable to reserve inventory");
    }
}

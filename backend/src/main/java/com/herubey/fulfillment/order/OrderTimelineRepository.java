package com.herubey.fulfillment.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderTimelineRepository extends JpaRepository<OrderTimelineEntry, UUID> {
    List<OrderTimelineEntry> findByOrderIdOrderByOccurredAtAsc(UUID orderId);
}

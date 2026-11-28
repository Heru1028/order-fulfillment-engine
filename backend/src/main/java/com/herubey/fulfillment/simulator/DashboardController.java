package com.herubey.fulfillment.simulator;

import com.herubey.fulfillment.dlt.DeadLetterEventRepository;
import com.herubey.fulfillment.inventory.Product;
import com.herubey.fulfillment.inventory.ProductRepository;
import com.herubey.fulfillment.order.Order;
import com.herubey.fulfillment.order.OrderRepository;
import com.herubey.fulfillment.order.OrderService;
import com.herubey.fulfillment.order.OrderService.CreateOrderItemRequest;
import com.herubey.fulfillment.order.OrderService.CreateOrderRequest;
import com.herubey.fulfillment.order.OrderStatus;
import com.herubey.fulfillment.outbox.OutboxEventRepository;
import com.herubey.fulfillment.shipping.FaultSimulationState;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardController {

    private static final List<String> DEMO_CUSTOMERS = List.of(
            "Apex Cloud Corp", "Vanguard Robotics", "Nimbus Data Systems",
            "Helios Biotech", "Meridian FinTech", "Stratos Logistics",
            "Cobalt AI Labs", "Atlas Telecom"
    );

    private static final List<String> DEMO_CITIES = List.of(
            "Austin, TX", "Seattle, WA", "New York, NY", "Chicago, IL",
            "San Jose, CA", "Denver, CO", "Boston, MA", "Miami, FL"
    );

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final DeadLetterEventRepository dltRepository;
    private final FaultSimulationState faultSimulationState;
    private final OrderService orderService;

    public record DashboardMetrics(
            long totalOrders,
            long completedOrders,
            long inProgressOrders,
            long cancelledOrders,
            long pendingOutboxEvents,
            long pendingDltEvents,
            int totalAvailableUnits,
            int totalReservedUnits,
            boolean carrierOutageEnabled
    ) {}

    public record FaultToggleRequest(boolean enabled) {}

    @GetMapping("/dashboard/metrics")
    public DashboardMetrics metrics() {
        long total = orderRepository.count();
        long completed = orderRepository.countByStatus(OrderStatus.COMPLETED);
        long cancelled = orderRepository.countByStatus(OrderStatus.CANCELLED);
        long inProgress = Math.max(0, total - completed - cancelled);
        long pendingOutbox = outboxEventRepository.countByStatus("PENDING");
        long pendingDlt = dltRepository.countByStatus("PENDING");

        List<Product> products = productRepository.findAll();
        int available = products.stream().mapToInt(Product::getAvailableQty).sum();
        int reserved = products.stream().mapToInt(Product::getReservedQty).sum();

        return new DashboardMetrics(
                total, completed, inProgress, cancelled,
                pendingOutbox, pendingDlt, available, reserved,
                faultSimulationState.isCarrierOutageEnabled()
        );
    }

    @GetMapping("/simulator/fault")
    public Map<String, Boolean> getFaultState() {
        return Map.of("carrierOutageEnabled", faultSimulationState.isCarrierOutageEnabled());
    }

    @PostMapping("/simulator/fault")
    public Map<String, Boolean> toggleFault(@RequestBody FaultToggleRequest request) {
        boolean state = faultSimulationState.setCarrierOutageEnabled(request.enabled());
        return Map.of("carrierOutageEnabled", state);
    }

    @PostMapping("/simulator/burst")
    public Map<String, Object> fireBurst(@RequestParam(defaultValue = "15") int count) {
        int clamped = Math.min(Math.max(count, 1), 50);
        List<Product> products = productRepository.findAllByOrderBySkuAsc();
        if (products.isEmpty()) {
            throw new IllegalStateException("No products seeded in inventory");
        }

        List<UUID> createdIds = new ArrayList<>();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int i = 0; i < clamped; i++) {
            String customer = DEMO_CUSTOMERS.get(rng.nextInt(DEMO_CUSTOMERS.size()));
            String city = DEMO_CITIES.get(rng.nextInt(DEMO_CITIES.size()));
            Product product = products.get(rng.nextInt(products.size()));
            int qty = rng.nextInt(1, 4);

            Order created = orderService.createOrder(
                    new CreateOrderRequest(
                            customer,
                            customer.toLowerCase().replace(" ", ".") + "@example.com",
                            city,
                            List.of(new CreateOrderItemRequest(product.getId(), qty))
                    ),
                    "burst-" + UUID.randomUUID()
            );
            createdIds.add(created.getId());
        }

        return Map.of(
                "createdCount", createdIds.size(),
                "orderIds", createdIds
        );
    }
}

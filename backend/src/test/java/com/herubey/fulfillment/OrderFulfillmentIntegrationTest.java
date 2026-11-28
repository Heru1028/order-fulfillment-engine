package com.herubey.fulfillment;

import com.herubey.fulfillment.dlt.DeadLetterEvent;
import com.herubey.fulfillment.dlt.DeadLetterEventRepository;
import com.herubey.fulfillment.dlt.DltController;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.inventory.Product;
import com.herubey.fulfillment.inventory.ProductRepository;
import com.herubey.fulfillment.order.Order;
import com.herubey.fulfillment.order.OrderRepository;
import com.herubey.fulfillment.order.OrderService;
import com.herubey.fulfillment.order.OrderService.CreateOrderItemRequest;
import com.herubey.fulfillment.order.OrderService.CreateOrderRequest;
import com.herubey.fulfillment.order.OrderStatus;
import com.herubey.fulfillment.shipping.FaultSimulationState;
import com.herubey.fulfillment.shipping.ShipmentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@EmbeddedKafka(
        partitions = 1,
        topics = {
                KafkaTopics.ORDERS_CREATED,
                KafkaTopics.INVENTORY_EVENTS,
                KafkaTopics.SHIPPING_EVENTS,
                KafkaTopics.ORDERS_CREATED_DLT,
                KafkaTopics.INVENTORY_EVENTS_DLT,
                KafkaTopics.SHIPPING_EVENTS_DLT
        }
)
class OrderFulfillmentIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private DeadLetterEventRepository dltRepository;

    @Autowired
    private DltController dltController;

    @Autowired
    private FaultSimulationState faultSimulationState;

    @AfterEach
    void resetFaultState() {
        faultSimulationState.setCarrierOutageEnabled(false);
    }

    @Test
    void happyPathSagaCompletesOrderAndDispatchesShipment() throws Exception {
        Product product = productRepository.findBySkuIgnoreCase("SKU-NVME-2TB").orElseThrow();
        int initialAvailable = product.getAvailableQty();

        Order created = orderService.createOrder(
                new CreateOrderRequest(
                        "Acme Cloud",
                        "ops@acme.io",
                        "Austin, TX",
                        List.of(new CreateOrderItemRequest(product.getId(), 2))
                ),
                "idem-happy-" + UUID.randomUUID()
        );

        awaitUntil(() -> orderRepository.findById(created.getId())
                .map(o -> o.getStatus() == OrderStatus.COMPLETED)
                .orElse(false), Duration.ofSeconds(15));

        Order completed = orderRepository.findById(created.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(shipmentRepository.findByOrderId(created.getId())).isPresent();

        Product updated = productRepository.findById(product.getId()).orElseThrow();
        assertThat(updated.getAvailableQty()).isEqualTo(initialAvailable - 2);
    }

    @Test
    void insufficientStockCompensatesAndCancelsOrder() throws Exception {
        Product product = productRepository.findBySkuIgnoreCase("SKU-RACK-42U").orElseThrow();

        Order created = orderService.createOrder(
                new CreateOrderRequest(
                        "Big Buyer",
                        "buyer@example.com",
                        "Seattle, WA",
                        List.of(new CreateOrderItemRequest(product.getId(), 9999))
                ),
                "idem-cancel-" + UUID.randomUUID()
        );

        awaitUntil(() -> orderRepository.findById(created.getId())
                .map(o -> o.getStatus() == OrderStatus.CANCELLED)
                .orElse(false), Duration.ofSeconds(15));

        Order cancelled = orderRepository.findById(created.getId()).orElseThrow();
        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.getFailureReason()).contains("Insufficient stock");
    }

    @Test
    void idempotencyKeyPreventsDuplicateOrderCreation() {
        Product product = productRepository.findBySkuIgnoreCase("SKU-RAM-64G").orElseThrow();
        String key = "idem-dup-" + UUID.randomUUID();
        CreateOrderRequest req = new CreateOrderRequest(
                "Repeat Client",
                "repeat@example.com",
                "Denver, CO",
                List.of(new CreateOrderItemRequest(product.getId(), 1))
        );

        Order first = orderService.createOrder(req, key);
        Order second = orderService.createOrder(req, key);

        assertThat(second.getId()).isEqualTo(first.getId());
    }

    @Test
    void carrierOutageRoutesToDltAndReplayRecoversOrder() throws Exception {
        Product product = productRepository.findBySkuIgnoreCase("SKU-NIC-100G").orElseThrow();
        faultSimulationState.setCarrierOutageEnabled(true);

        Order created = orderService.createOrder(
                new CreateOrderRequest(
                        "Resilient Corp",
                        "sre@resilient.io",
                        "Chicago, IL",
                        List.of(new CreateOrderItemRequest(product.getId(), 1))
                ),
                "idem-dlt-" + UUID.randomUUID()
        );

        awaitUntil(() -> dltRepository.findAllByOrderByCreatedAtDesc().stream()
                .anyMatch(e -> created.getId().toString().equals(e.getEventKey()) && "PENDING".equals(e.getStatus())),
                Duration.ofSeconds(15));

        DeadLetterEvent dltEvent = dltRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(e -> created.getId().toString().equals(e.getEventKey()) && "PENDING".equals(e.getStatus()))
                .findFirst()
                .orElseThrow();

        // Recover carrier and replay DLT event
        faultSimulationState.setCarrierOutageEnabled(false);
        dltController.replay(dltEvent.getId());

        awaitUntil(() -> orderRepository.findById(created.getId())
                .map(o -> o.getStatus() == OrderStatus.COMPLETED)
                .orElse(false), Duration.ofSeconds(15));

        Order recovered = orderRepository.findById(created.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(shipmentRepository.findByOrderId(created.getId())).isPresent();
    }

    private void awaitUntil(java.util.function.BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(150);
        }
        assertThat(condition.getAsBoolean()).as("Condition was not met within " + timeout).isTrue();
    }
}

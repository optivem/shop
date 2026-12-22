package com.mycompany.myshop.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.backendtest.configuration.TestcontainersConfiguration;
import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.CouponCode;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.OrderPricing;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.Sku;
import com.mycompany.myshop.backend.infrastructure.persistence.adapters.OrderRepositoryAdapter;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import com.mycompany.myshop.backend.infrastructure.persistence.repositories.OrderJpaRepository;
import java.util.ArrayList;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

// No ERP stub -> no DSL refactor -> no latest/legacy twin. This test drives the real database
// through JPA and stubs nothing at all.
//
// The subject is the whole persistence adapter stack the clean-architecture refactor introduced:
// the domain POJO goes in through the OrderRepository port, OrderMapper turns it into an
// OrderJpaEntity, Hibernate writes it to real Postgres, and the read-back comes all the way home as
// a domain Order again. That mapping is where the domain's Money/Rate meet the columns' plain
// DECIMAL, and it has no other test -- backend-java's equivalent had no mapping to get wrong.
//
// @DataJpaTest rather than @SpringBootTest: layer 2 is one adapter, so booting the whole context
// would let an unrelated bean (e.g. an ERP gateway misconfiguration) redden a repository test.
// @DataJpaTest scans JPA repositories and entities but not @Component, so the adapter under test is
// registered explicitly by @Import.
// replace = NONE keeps the Testcontainers Postgres supplied by @Import(TestcontainersConfiguration)
// instead of substituting an embedded database -- the schema is Flyway-built and ddl-auto is
// `validate`, so this test is only meaningful against real Postgres.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, OrderRepositoryAdapter.class})
class OrderRepositoryIntegrationTest {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private OrderJpaRepository jpaRepository;

    // Outside the test's transaction: the release runs in one of its own and must see the order.
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void releasingAShipmentKeepsTheStoredOneAndMakesAStaleStoreFailOtherwise() {
        var number = OrderNumber.of("ORD-RELEASE");
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        var order = Order.place(number, Instant.parse("2026-01-01T00:00:00Z"), Country.of("US"),
                Sku.of("BOOK-123"), pricing, null);
        orderRepository.add(order);
        var version = orderRepository.shippingVersion(number);
        var cancelled = new ArrayList<String>();

        orderRepository.releaseUnlessShippedWith(number, "TRK-OTHER", () -> cancelled.add("TRK-OTHER"));
        order.ship("TRK-OTHER");

        assertThat(orderRepository.storeShipment(order, version)).isFalse();
        assertThat(orderRepository.storeShipment(order, orderRepository.shippingVersion(number))).isTrue();
        orderRepository.releaseUnlessShippedWith(number, "TRK-OTHER", () -> cancelled.add("again"));
        assertThat(cancelled).containsExactly("TRK-OTHER");
        jpaRepository.deleteAll();
    }

    @Test
    void savesAndReadsBackOrder() {
        var pricing = new OrderPricing(
            Money.of("10.00"), 2, Money.of("20.00"),
            Rate.ZERO, Money.ZERO, Money.of("20.00"),
            Rate.of("0.1000"), Money.of("2.00"), Money.of("22.00"));

        var order = Order.restore(
            OrderNumber.of("ORD-001"),
            Instant.parse("2026-01-01T00:00:00Z"),
            Country.of("US"),
            Sku.of("BOOK-123"),
            pricing,
            OrderStatus.PLACED,
            null
        );

        orderRepository.add(order);
        forceDatabaseRoundTrip();

        var found = orderRepository.findByOrderNumber(OrderNumber.of("ORD-001"));
        assertThat(found).isPresent();
        assertThat(found.get().getSku()).isEqualTo(Sku.of("BOOK-123"));
        assertThat(found.get().getPricing().totalPrice()).isEqualTo(Money.of("22.00"));
        assertThat(found.get().getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void savesAndReadsBackEveryPricedField() {
        var pricing = new OrderPricing(
            Money.of("10.00"), 3, Money.of("30.00"),
            Rate.of("0.1000"), Money.of("3.00"), Money.of("27.00"),
            Rate.of("0.2000"), Money.of("5.40"), Money.of("32.40"));

        orderRepository.add(Order.restore(
            OrderNumber.of("ORD-002"),
            Instant.parse("2026-01-02T00:00:00Z"),
            Country.of("DE"),
            Sku.of("BOOK-456"),
            pricing,
            OrderStatus.PLACED,
            CouponCode.of("SAVE10")
        ));
        forceDatabaseRoundTrip();

        var found = orderRepository.findByOrderNumber(OrderNumber.of("ORD-002"));
        assertThat(found).isPresent();
        assertThat(found.get().getPricing()).isEqualTo(pricing);
        assertThat(found.get().getCountry()).isEqualTo(Country.of("DE"));
        assertThat(found.get().getAppliedCouponCode()).isEqualTo(CouponCode.of("SAVE10"));
        assertThat(found.get().getOrderTimestamp())
            .isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
    }

    @Test
    void shipsAPlacedOrderOnceAndReadsBackItsTrackingNumber() {
        orderRepository.add(placedOrder("ORD-003"));
        forceDatabaseRoundTrip();
        var order = orderRepository.findByOrderNumber(OrderNumber.of("ORD-003")).orElseThrow();
        order.ship("TRK-000001");

        assertThat(orderRepository.update(order)).isTrue();
        assertThat(orderRepository.update(order)).isFalse();

        var found = orderRepository.findByOrderNumber(OrderNumber.of("ORD-003")).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(found.getTrackingNumber()).isEqualTo("TRK-000001");
    }

    @Test
    void keepsAShippedOrderWhenACancelOrDeliverReadItBeforeItWasShipped() {
        var orderNumber = OrderNumber.of("ORD-005");
        orderRepository.add(placedOrder("ORD-005"));
        var cancelled = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        var delivered = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        var shipped = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        cancelled.cancel();
        delivered.deliver();
        shipped.ship("TRK-000005");
        orderRepository.update(shipped);

        assertThat(orderRepository.update(cancelled)).isFalse();
        assertThat(orderRepository.update(delivered)).isFalse();

        var found = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(found.getTrackingNumber()).isEqualTo("TRK-000005");
    }

    @Test
    void deliversAShippedOrderOnlyWhileItIsShipped() {
        var orderNumber = OrderNumber.of("ORD-004");
        orderRepository.add(placedOrder("ORD-004"));

        orderRepository.deliverIfShipped(orderNumber);
        assertThat(orderRepository.findByOrderNumber(orderNumber).orElseThrow().getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(orderRepository.findShippedByOrderNumber(orderNumber)).isEmpty();

        var order = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        order.ship("TRK-000001");
        orderRepository.update(order);
        assertThat(orderRepository.findShippedByOrderNumber(orderNumber)).isPresent();

        orderRepository.deliverIfShipped(orderNumber);
        orderRepository.deliverIfShipped(orderNumber);
        var delivered = orderRepository.findByOrderNumber(orderNumber).orElseThrow();
        assertThat(delivered.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.getTrackingNumber()).isEqualTo("TRK-000001");
    }

    private static Order placedOrder(String orderNumber) {
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        return Order.place(OrderNumber.of(orderNumber), Instant.parse("2026-01-01T00:00:00Z"), Country.of("US"),
            Sku.of("BOOK-123"), pricing, null);
    }

    private void forceDatabaseRoundTrip() {
        entityManager.flush();
        entityManager.clear();
    }
}

package com.mycompany.myshop.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mycompany.myshop.backend.backendtest.configuration.TestcontainersConfiguration;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

// No ERP stub -> no DSL refactor -> no latest/legacy twin. This test drives the real database
// through JPA and stubs nothing at all.
//
// @DataJpaTest rather than @SpringBootTest: layer 2 is one adapter, so booting the whole context
// would let an unrelated bean (e.g. an ERP gateway misconfiguration) redden a repository test.
// replace = NONE keeps the Testcontainers Postgres supplied by @Import(TestcontainersConfiguration)
// instead of substituting an embedded database -- the schema is Flyway-built and ddl-auto is
// `validate`, so this test is only meaningful against real Postgres.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OrderRepositoryIntegrationTest {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    // Outside the test's transaction: the release runs in one of its own and must see the order.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void releasingAShipmentKeepsTheStoredOneAndMakesAStaleSaveFailOtherwise() {
        var order = new Order("ORD-RELEASE", Instant.parse("2026-01-01T00:00:00Z"), "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10.00"), new BigDecimal("0.10"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                OrderStatus.PLACED, null, "customer-sub", "customer1");
        order.setTrackingNumber("TRK-STORED");
        orderRepository.save(order);
        var loadedEarlier = orderRepository.findByOrderNumber("ORD-RELEASE").orElseThrow();
        var cancelled = new ArrayList<String>();

        orderRepository.releaseUnlessShippedWith("ORD-RELEASE", "TRK-STORED", () -> cancelled.add("TRK-STORED"));
        orderRepository.releaseUnlessShippedWith("ORD-RELEASE", "TRK-OTHER", () -> cancelled.add("TRK-OTHER"));

        assertThat(cancelled).containsExactly("TRK-OTHER");
        loadedEarlier.setStatus(OrderStatus.SHIPPED);
        assertThatThrownBy(() -> orderRepository.save(loadedEarlier))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        orderRepository.deleteAll();
    }

    @Test
    void savesAndReadsBackOrder() {
        var order = new Order(
            "ORD-001",
            Instant.parse("2026-01-01T00:00:00Z"),
            "US",
            "BOOK-123",
            2,
            new BigDecimal("10.00"),
            new BigDecimal("20.00"),
            new BigDecimal("0.0000"),
            new BigDecimal("0.00"),
            new BigDecimal("20.00"),
            new BigDecimal("0.1000"),
            new BigDecimal("2.00"),
            new BigDecimal("22.00"),
            OrderStatus.PLACED,
            null,
            "customer-sub",
            "customer1"
        );

        orderRepository.save(order);
        forceDatabaseRoundTrip();

        var found = orderRepository.findByOrderNumber("ORD-001");
        assertThat(found).isPresent();
        assertThat(found.get().getSku()).isEqualTo("BOOK-123");
        assertThat(found.get().getTotalPrice()).isEqualByComparingTo(new BigDecimal("22.00"));
        assertThat(found.get().getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    /**
     * Pushes pending writes to the database and detaches everything, so the next read is a real
     * round trip. Needed because {@code @DataJpaTest} wraps each test in a transaction: without it a
     * read-back is served from Hibernate's first-level cache and hands back the very object just
     * saved, passing even if the entity-to-table mapping were broken.
     *
     * <p>Only round-trip tests (write, then read back through the repository) need this. A read-only
     * test over seeded data has nothing pending to flush.
     */
    private void forceDatabaseRoundTrip() {
        entityManager.flush();
        entityManager.clear();
    }
}

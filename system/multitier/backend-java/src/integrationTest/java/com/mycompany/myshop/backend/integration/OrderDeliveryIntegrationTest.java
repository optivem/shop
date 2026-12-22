package com.mycompany.myshop.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.backend.backendtest.configuration.TestcontainersConfiguration;
import com.mycompany.myshop.backend.core.dtos.CurrentUser;
import com.mycompany.myshop.backend.core.dtos.TrackOrderResponse;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentResponse;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentStatus;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException.Operation;
import com.mycompany.myshop.backend.core.exceptions.NotExistValidationException;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.OrderService;
import com.mycompany.myshop.backend.core.services.external.CarrierGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** A shipped order becomes DELIVERED in the database once the carrier reports it, however many look at once. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OrderDeliveryIntegrationTest {

    private static final CurrentUser OWNER = new CurrentUser("customer-sub", "customer1", false);
    private static final CurrentUser OTHER_CUSTOMER = new CurrentUser("other-sub", "customer2", false);
    private static final CurrentUser ADMIN = new CurrentUser("admin-sub", "admin1", true);
    private static final String TRACKING_NUMBER = "TRK-000001";
    private static final int VIEWERS = 4;
    private static final int TIMEOUT_SECONDS = 20;

    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderRepository orderRepository;
    @MockitoBean
    private CarrierGateway carrierGateway;

    @BeforeEach
    void clearOrders() {
        orderRepository.deleteAll();
    }

    @Test
    void viewingAnOrderTheCarrierDeliveredMovesItToDelivered() {
        givenOrder(OrderStatus.SHIPPED);
        when(carrierGateway.getShipment(TRACKING_NUMBER)).thenReturn(shipment(CarrierShipmentStatus.DELIVERED));

        assertThat(orderService.getOrder("ORD-001", OWNER).getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(storedStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void trackingIsForTheOwnerAndAnAdminOnly() {
        givenOrder(OrderStatus.SHIPPED);
        when(carrierGateway.getShipment(TRACKING_NUMBER)).thenReturn(shipment(CarrierShipmentStatus.IN_TRANSIT));
        var inTransit = new TrackOrderResponse(TRACKING_NUMBER, CarrierShipmentStatus.IN_TRANSIT);

        assertThat(orderService.trackOrder("ORD-001", OWNER)).isEqualTo(inTransit);
        assertThat(orderService.trackOrder("ORD-001", ADMIN)).isEqualTo(inTransit);
        assertThat(catchThrowable(() -> orderService.trackOrder("ORD-001", OTHER_CUSTOMER)))
                .isInstanceOf(NotExistValidationException.class)
                .hasMessage("Order ORD-001 does not exist.");
        assertThat(storedStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void anotherCustomersViewNeverReachesTheCarrier() {
        givenOrder(OrderStatus.SHIPPED);

        assertThat(catchThrowable(() -> orderService.getOrder("ORD-001", OTHER_CUSTOMER)))
                .isInstanceOf(NotExistValidationException.class);
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void theDetailsShowTheStoredStatusWhenTheCarrierIsUnavailable() {
        givenOrder(OrderStatus.SHIPPED);
        when(carrierGateway.getShipment(TRACKING_NUMBER))
                .thenThrow(new CarrierUnavailableException(Operation.TRACKING, "down"));

        var details = orderService.getOrder("ORD-001", OWNER);

        assertThat(details.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(details.getTrackingNumber()).isEqualTo(TRACKING_NUMBER);
        verify(carrierGateway).getShipment(TRACKING_NUMBER);
    }

    @Test
    void concurrentViewsAllSeeTheDeliveryAndNoneConflicts() throws Exception {
        givenOrder(OrderStatus.SHIPPED);
        // Every viewer has read the order as SHIPPED before any of them records the delivery.
        var barrier = new CyclicBarrier(VIEWERS);
        when(carrierGateway.getShipment(TRACKING_NUMBER)).thenAnswer(invocation -> {
            barrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return shipment(CarrierShipmentStatus.DELIVERED);
        });

        var pool = Executors.newFixedThreadPool(VIEWERS);
        try {
            var views = new ArrayList<Future<OrderStatus>>();
            for (int i = 0; i < VIEWERS; i++) {
                views.add(pool.submit(() -> orderService.getOrder("ORD-001", OWNER).getStatus()));
            }
            for (var view : views) {
                assertThat(view.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isEqualTo(OrderStatus.DELIVERED);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(storedStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void onlyAShippedOrderIsMovedToDelivered() {
        givenOrder(OrderStatus.CANCELLED);

        assertThat(orderRepository.deliverIfShipped("ORD-001")).isZero();
        assertThat(storedStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    private OrderStatus storedStatus() {
        return orderRepository.findByOrderNumber("ORD-001").orElseThrow().getStatus();
    }

    private void givenOrder(OrderStatus status) {
        var order = new Order("ORD-001", Instant.parse("2026-01-01T00:00:00Z"), "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("0.0000"), new BigDecimal("0.00"),
                new BigDecimal("10.00"), new BigDecimal("0.1000"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                status, null, "customer-sub", "customer1");
        order.setTrackingNumber(TRACKING_NUMBER);
        orderRepository.save(order);
    }

    private static CarrierShipmentResponse shipment(CarrierShipmentStatus status) {
        var shipment = new CarrierShipmentResponse();
        shipment.setTrackingNumber(TRACKING_NUMBER);
        shipment.setStatus(status);
        return shipment;
    }
}

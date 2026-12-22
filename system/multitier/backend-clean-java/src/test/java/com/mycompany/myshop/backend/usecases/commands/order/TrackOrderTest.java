package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.exceptions.ValidationException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException.Operation;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.services.ShipmentTracker;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.OrderPricing;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;
import com.mycompany.myshop.backend.domain.values.Sku;
import com.mycompany.myshop.backend.usecases.CurrentUser;
import com.mycompany.myshop.backend.usecases.UseCaseError;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackOrderTest {

    private static final OrderNumber ORDER_NUMBER = OrderNumber.of("ORD-001");
    private static final String TRACKING_NUMBER = "TRK-000001";
    private static final CurrentUser OWNER = new CurrentUser("customer-sub", "customer1", false);
    private static final CurrentUser OTHER_CUSTOMER = new CurrentUser("other-sub", "customer2", false);
    private static final CurrentUser ADMIN = new CurrentUser("admin-sub", "admin1", true);

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CarrierGateway carrierGateway;

    private TrackOrder trackOrder;

    @BeforeEach
    void setUp() {
        trackOrder = new TrackOrder(orderRepository, new ShipmentTracker(orderRepository, carrierGateway));
    }

    @Test
    void theOwnerAndAnAdminSeeWhereTheShipmentIs() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER)).thenReturn(ShipmentStatus.IN_TRANSIT);
        var inTransit = new TrackOrderResponse(TRACKING_NUMBER, "IN_TRANSIT");

        assertThat(trackOrder.execute(new TrackOrderRequest("ORD-001", OWNER)).value()).isEqualTo(inTransit);
        assertThat(trackOrder.execute(new TrackOrderRequest("ORD-001", ADMIN)).value()).isEqualTo(inTransit);
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void anotherCustomersOrderIsReportedAsNotFound() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);

        var result = trackOrder.execute(new TrackOrderRequest("ORD-001", OTHER_CUSTOMER));

        assertThat(result.error()).isEqualTo(new UseCaseError.NotFound("Order", "ORD-001"));
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void aDeliveryTheCarrierReportsMovesTheOrderToDelivered() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER)).thenReturn(ShipmentStatus.DELIVERED);

        var result = trackOrder.execute(new TrackOrderRequest("ORD-001", OWNER));

        assertThat(result.value()).isEqualTo(new TrackOrderResponse(TRACKING_NUMBER, "DELIVERED"));
        verify(orderRepository).deliverIfShipped(ORDER_NUMBER);
    }

    @Test
    void aDeliveredOrderDoesNotAskTheCarrierAgain() {
        givenOrder(OrderStatus.DELIVERED, TRACKING_NUMBER);

        var result = trackOrder.execute(new TrackOrderRequest("ORD-001", OWNER));

        assertThat(result.value()).isEqualTo(new TrackOrderResponse(TRACKING_NUMBER, "DELIVERED"));
        verifyNoInteractions(carrierGateway);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PLACED", "CANCELLED", "DELIVERED"})
    void anOrderWithoutAShipmentCannotBeTracked(OrderStatus status) {
        givenOrder(status, null);

        assertThatThrownBy(() -> trackOrder.execute(new TrackOrderRequest("ORD-001", OWNER)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Order has no shipment to track");
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void failsWhenTheCarrierIsUnavailable() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER))
                .thenThrow(new CarrierGatewayException(Operation.TRACKING, "down"));

        assertThatThrownBy(() -> trackOrder.execute(new TrackOrderRequest("ORD-001", OWNER)))
                .isInstanceOf(CarrierGatewayException.class);
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    private void givenOrder(OrderStatus status, String trackingNumber) {
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        var order = Order.restore(ORDER_NUMBER, Instant.parse("2025-06-15T10:00:00Z"), Country.of("US"),
                Sku.of("BOOK-123"), pricing, status, null, "customer-sub", "customer1", null, trackingNumber);
        when(orderRepository.findByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.of(order));
    }
}

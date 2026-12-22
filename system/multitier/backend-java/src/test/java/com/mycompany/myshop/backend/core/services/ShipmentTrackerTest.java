package com.mycompany.myshop.backend.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.backend.core.dtos.TrackOrderResponse;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentResponse;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentStatus;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException.Operation;
import com.mycompany.myshop.backend.core.exceptions.ValidationException;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.external.CarrierGateway;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Following a shipment and recording the delivery the carrier reports (UC-015). */
@ExtendWith(MockitoExtension.class)
class ShipmentTrackerTest {

    private static final String TRACKING_NUMBER = "TRK-000001";

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CarrierGateway carrierGateway;

    @InjectMocks
    private ShipmentTracker shipmentTracker;

    @Test
    void trackingAShipmentInTransitLeavesTheOrderShipped() {
        carrierReports(CarrierShipmentStatus.IN_TRANSIT);

        assertThat(shipmentTracker.track(order(OrderStatus.SHIPPED, TRACKING_NUMBER)))
                .isEqualTo(new TrackOrderResponse(TRACKING_NUMBER, CarrierShipmentStatus.IN_TRANSIT));
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void trackingADeliveredShipmentMovesTheOrderToDelivered() {
        carrierReports(CarrierShipmentStatus.DELIVERED);

        assertThat(shipmentTracker.track(order(OrderStatus.SHIPPED, TRACKING_NUMBER)))
                .isEqualTo(new TrackOrderResponse(TRACKING_NUMBER, CarrierShipmentStatus.DELIVERED));
        verify(orderRepository).deliverIfShipped("ORD-001");
    }

    @Test
    void trackingADeliveredOrderDoesNotAskTheCarrierAgain() {
        assertThat(shipmentTracker.track(order(OrderStatus.DELIVERED, TRACKING_NUMBER)))
                .isEqualTo(new TrackOrderResponse(TRACKING_NUMBER, CarrierShipmentStatus.DELIVERED));
        verifyNoInteractions(carrierGateway, orderRepository);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PLACED", "CANCELLED", "DELIVERED"})
    void anOrderWithoutAShipmentCannotBeTracked(OrderStatus status) {
        var thrown = catchThrowable(() -> shipmentTracker.track(order(status, null)));

        assertThat(thrown).isInstanceOf(ValidationException.class).hasMessage("Order has no shipment to track");
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void trackingFailsWhenTheCarrierIsUnavailable() {
        carrierIsDown();

        var thrown = catchThrowable(() -> shipmentTracker.track(order(OrderStatus.SHIPPED, TRACKING_NUMBER)));

        assertThat(thrown).isInstanceOf(CarrierUnavailableException.class);
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void theDetailsStatusIsDeliveredOnceTheCarrierReportsTheDelivery() {
        carrierReports(CarrierShipmentStatus.DELIVERED);

        assertThat(shipmentTracker.statusOfShipped(order(OrderStatus.SHIPPED, TRACKING_NUMBER)))
                .isEqualTo(OrderStatus.DELIVERED);
        verify(orderRepository).deliverIfShipped("ORD-001");
    }

    @Test
    void theDetailsStatusStaysShippedWhileTheShipmentIsInTransit() {
        carrierReports(CarrierShipmentStatus.IN_TRANSIT);

        assertThat(shipmentTracker.statusOfShipped(order(OrderStatus.SHIPPED, TRACKING_NUMBER)))
                .isEqualTo(OrderStatus.SHIPPED);
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void theDetailsStatusIsTheStoredOneWhenTheCarrierIsUnavailable() {
        carrierIsDown();

        assertThat(shipmentTracker.statusOfShipped(order(OrderStatus.SHIPPED, TRACKING_NUMBER)))
                .isEqualTo(OrderStatus.SHIPPED);
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    private void carrierReports(CarrierShipmentStatus status) {
        var shipment = new CarrierShipmentResponse();
        shipment.setTrackingNumber(TRACKING_NUMBER);
        shipment.setStatus(status);
        when(carrierGateway.getShipment(TRACKING_NUMBER)).thenReturn(shipment);
    }

    private void carrierIsDown() {
        when(carrierGateway.getShipment(TRACKING_NUMBER))
                .thenThrow(new CarrierUnavailableException(Operation.TRACKING, "down"));
    }

    private static Order order(OrderStatus status, String trackingNumber) {
        var order = new Order("ORD-001", Instant.parse("2025-06-15T10:00:00Z"), "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10.00"), new BigDecimal("0.10"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                status, null, "customer-sub", "customer1");
        order.setTrackingNumber(trackingNumber);
        return order;
    }
}

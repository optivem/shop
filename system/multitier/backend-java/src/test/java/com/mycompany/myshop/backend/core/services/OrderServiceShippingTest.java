package com.mycompany.myshop.backend.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.backend.core.dtos.CurrentUser;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentResponse;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException.Operation;
import com.mycompany.myshop.backend.core.exceptions.NotExistValidationException;
import com.mycompany.myshop.backend.core.exceptions.ValidationException;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.external.CarrierGateway;
import com.mycompany.myshop.backend.core.services.external.ClockGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Shipping an order through the carrier (UC-012). */
@ExtendWith(MockitoExtension.class)
class OrderServiceShippingTest {

    private static final CurrentUser CUSTOMER = new CurrentUser("customer-sub", "customer1", false);
    private static final Instant NORMAL_TIME = Instant.parse("2025-06-15T10:00:00Z");

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ClockGateway clockGateway;
    @Mock
    private CarrierGateway carrierGateway;

    @InjectMocks
    private OrderService orderService;

    @Test
    void shipOrderSendsAPlacedOrderToTheCarrierAndKeepsItsTrackingNumber() {
        var order = givenOrder(OrderStatus.PLACED, null);
        var shipment = new CarrierShipmentResponse();
        shipment.setTrackingNumber("TRK-000001");
        when(carrierGateway.createShipment("ORD-001")).thenReturn(shipment);

        orderService.shipOrder("ORD-001");

        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(order.getTrackingNumber()).isEqualTo("TRK-000001");
        verify(orderRepository).save(order);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PLACED", mode = EnumSource.Mode.EXCLUDE)
    void shipOrderRefusesAnOrderThatIsNotPlacedWithoutAskingTheCarrier(OrderStatus status) {
        var order = givenOrder(status, null);

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isInstanceOf(ValidationException.class)
                .hasMessage("Order cannot be shipped in its current status");
        assertThat(order.getStatus()).isEqualTo(status);
        verifyNoInteractions(carrierGateway);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void shipOrderLeavesTheOrderPlacedWhenTheCarrierIsUnavailable() {
        var order = givenOrder(OrderStatus.PLACED, null);
        when(carrierGateway.createShipment("ORD-001"))
                .thenThrow(new CarrierUnavailableException(Operation.SHIPPING, "down"));

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isInstanceOf(CarrierUnavailableException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(order.getTrackingNumber()).isNull();
        verify(orderRepository, never()).save(any());
    }

    @Test
    void shipOrderCancelsTheShipmentWhenTheOrderCannotBeSaved() {
        givenShipmentBooked();
        var failure = givenSaveFails();

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isSameAs(failure);
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void shipOrderCancelsTheShipmentOfAnOrderCancelledWhileTheCarrierWasAsked() {
        var order = givenShipmentBooked();
        // The version check refuses the save of an order another request has changed.
        when(orderRepository.save(order))
                .thenThrow(new ObjectOptimisticLockingFailureException(Order.class, "ORD-001"));

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void shipOrderKeepsTheShipmentAnotherRequestAlreadyStoredOnTheOrder() {
        givenShipmentBooked();
        givenSaveFails();
        when(orderRepository.existsByOrderNumberAndTrackingNumber("ORD-001", "TRK-000001")).thenReturn(true);

        catchThrowable(() -> orderService.shipOrder("ORD-001"));

        verify(carrierGateway, never()).cancelShipment(any());
    }

    @Test
    void shipOrderReportsTheSaveFailureWhenTheShipmentCannotBeCancelled() {
        givenShipmentBooked();
        var failure = givenSaveFails();
        doThrow(new CarrierUnavailableException(Operation.SHIPPING, "down"))
                .when(carrierGateway).cancelShipment("TRK-000001");

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isSameAs(failure);
    }

    @Test
    void shipOrderReportsAnOrderThatDoesNotExist() {
        when(orderRepository.findByOrderNumber("ORD-999")).thenReturn(Optional.empty());

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-999"));

        assertThat(thrown).isInstanceOf(NotExistValidationException.class)
                .hasMessage("Order ORD-999 does not exist.");
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void aShippedOrderCannotBeCancelled() {
        when(clockGateway.getCurrentTime()).thenReturn(NORMAL_TIME);
        var order = givenOrder(OrderStatus.SHIPPED, "TRK-000001");

        var thrown = catchThrowable(() -> orderService.cancelOrder("ORD-001", CUSTOMER));

        assertThat(thrown).isInstanceOf(ValidationException.class)
                .hasMessage("Order cannot be cancelled in its current status");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void orderDetailsShowTheTrackingNumber() {
        givenOrder(OrderStatus.DELIVERED, "TRK-000001");

        assertThat(orderService.getOrder("ORD-001", CUSTOMER).getTrackingNumber()).isEqualTo("TRK-000001");
    }

    private Order givenShipmentBooked() {
        var order = givenOrder(OrderStatus.PLACED, null);
        var shipment = new CarrierShipmentResponse();
        shipment.setTrackingNumber("TRK-000001");
        when(carrierGateway.createShipment("ORD-001")).thenReturn(shipment);
        return order;
    }

    private RuntimeException givenSaveFails() {
        var failure = new IllegalStateException("database is down");
        when(orderRepository.save(any())).thenThrow(failure);
        return failure;
    }

    private Order givenOrder(OrderStatus status, String trackingNumber) {
        var order = new Order("ORD-001", NORMAL_TIME, "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10.00"), new BigDecimal("0.10"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                status, null, "customer-sub", "customer1");
        order.setTrackingNumber(trackingNumber);
        when(orderRepository.findByOrderNumber("ORD-001")).thenReturn(Optional.of(order));
        return order;
    }
}

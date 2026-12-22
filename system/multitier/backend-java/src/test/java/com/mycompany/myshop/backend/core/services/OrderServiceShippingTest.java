package com.mycompany.myshop.backend.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/** Shipping an order through the carrier (UC-012). */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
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
        givenTheStoredOrderHasNoShipment();
        var failure = givenSaveFails();

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isSameAs(failure);
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void shipOrderCancelsTheShipmentOfAnOrderCancelledWhileTheCarrierWasAsked() {
        var order = givenShipmentBooked();
        givenTheStoredOrderHasNoShipment();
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
        // The repository finds the order stored with this shipment, so it does not run the cancel.

        catchThrowable(() -> orderService.shipOrder("ORD-001"));

        verify(carrierGateway, never()).cancelShipment(any());
    }

    @Test
    void shipOrderReportsTheSaveFailureWhenTheShipmentCannotBeCancelled() {
        givenShipmentBooked();
        givenTheStoredOrderHasNoShipment();
        var failure = givenSaveFails();
        doThrow(new CarrierUnavailableException(Operation.SHIPPING, "down"))
                .when(carrierGateway).cancelShipment("TRK-000001");

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isSameAs(failure);
    }

    @Test
    void shipOrderNeverStoresACancelledShipmentWhenARacingShipFailsToSave() {
        var stored = newOrder(OrderStatus.PLACED, null);
        stored.setVersion(0L);
        when(orderRepository.findByOrderNumber("ORD-001")).thenAnswer(invocation -> {
            var loaded = newOrder(stored.getStatus(), stored.getTrackingNumber());
            loaded.setVersion(stored.getVersion());
            return Optional.of(loaded);
        });
        // The first save fails for a reason of its own; a later one passes only the version check.
        var saves = new AtomicInteger();
        when(orderRepository.save(any())).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            if (saves.getAndIncrement() == 0) {
                throw new IllegalStateException("connection reset");
            }
            if (!order.getVersion().equals(stored.getVersion())) {
                throw new ObjectOptimisticLockingFailureException(Order.class, "ORD-001");
            }
            stored.setStatus(order.getStatus());
            stored.setTrackingNumber(order.getTrackingNumber());
            return order;
        });
        //RELEASE
        doAnswer(invocation -> {
            if (!invocation.getArgument(1).equals(stored.getTrackingNumber())) {
                stored.setVersion(stored.getVersion() + 1);
                invocation.<Runnable>getArgument(2).run();
            }
            return null;
        }).when(orderRepository).releaseUnlessShippedWith(eq("ORD-001"), eq("TRK-000001"), any());
        //END
        var asked = new AtomicInteger();
        when(carrierGateway.createShipment("ORD-001")).thenAnswer(invocation -> {
            // A second ship runs from start to end while the first one holds the same shipment.
            if (asked.getAndIncrement() == 0) {
                catchThrowable(() -> orderService.shipOrder("ORD-001"));
            }
            var shipment = new CarrierShipmentResponse();
            shipment.setTrackingNumber("TRK-000001");
            return shipment;
        });

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        verify(carrierGateway, atLeastOnce()).cancelShipment("TRK-000001");
        assertThat(stored.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(thrown).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void shipOrderDoesNotCancelAndLogsWhenTheStoredOrderCannotBeRead(CapturedOutput output) {
        givenShipmentBooked();
        var failure = givenSaveFails();
        doThrow(new IllegalStateException("no connection"))
                .when(orderRepository).releaseUnlessShippedWith(eq("ORD-001"), eq("TRK-000001"), any());

        var thrown = catchThrowable(() -> orderService.shipOrder("ORD-001"));

        assertThat(thrown).isSameAs(failure);
        verify(carrierGateway, never()).cancelShipment(any());
        assertThat(output).contains("Could not release the carrier shipment TRK-000001 of order ORD-001");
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

    private void givenTheStoredOrderHasNoShipment() {
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(2).run();
            return null;
        }).when(orderRepository).releaseUnlessShippedWith(eq("ORD-001"), eq("TRK-000001"), any());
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
        var order = newOrder(status, trackingNumber);
        when(orderRepository.findByOrderNumber("ORD-001")).thenReturn(Optional.of(order));
        return order;
    }

    private static Order newOrder(OrderStatus status, String trackingNumber) {
        var order = new Order("ORD-001", NORMAL_TIME, "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10.00"), new BigDecimal("0.10"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                status, null, "customer-sub", "customer1");
        order.setTrackingNumber(trackingNumber);
        return order;
    }
}

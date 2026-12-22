package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.exceptions.ValidationException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException.Operation;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.OrderPricing;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.Sku;
import com.mycompany.myshop.backend.usecases.UseCaseError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class ShipOrderTest {

    private static final OrderNumber ORDER_NUMBER = OrderNumber.of("ORD-001");

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CarrierGateway carrierGateway;

    @InjectMocks
    private ShipOrder shipOrder;

    @Test
    void shipsAPlacedOrderAndKeepsItsTrackingNumber() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenReturn(true);

        var result = shipOrder.execute(new ShipOrderRequest("ORD-001"));

        assertThat(result.isOk()).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(order.getTrackingNumber()).isEqualTo("TRK-000001");
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PLACED", mode = EnumSource.Mode.EXCLUDE)
    void refusesAnOrderThatIsNotPlacedWithoutAskingTheCarrier(OrderStatus status) {
        givenOrder(status);

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Order cannot be shipped in its current status");
        verifyNoInteractions(carrierGateway);
        verify(orderRepository, never()).storeShipment(any(), anyLong());
    }

    @Test
    void cancelsTheShipmentOfAnOrderThatStoppedBeingPlacedWhileTheCarrierWasAsked() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenReturn(false);
        givenTheStoredOrderHasNoShipment();

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Order cannot be shipped in its current status");
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void keepsTheShipmentAnotherRequestAlreadyStoredOnTheOrder() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenReturn(false);
        // The repository finds the order stored with this shipment, so it does not run the cancel.

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class);
        verify(carrierGateway, never()).cancelShipment(any());
    }

    @Test
    void cancelsTheShipmentWhenTheOrderCannotBeSaved() {
        var order = givenOrder(OrderStatus.PLACED);
        var failure = new IllegalStateException("database is down");
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenThrow(failure);
        givenTheStoredOrderHasNoShipment();

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001"))).isSameAs(failure);
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void reportsTheSaveFailureWhenTheShipmentCannotBeCancelled() {
        var order = givenOrder(OrderStatus.PLACED);
        var failure = new IllegalStateException("database is down");
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenThrow(failure);
        givenTheStoredOrderHasNoShipment();
        doThrow(new CarrierGatewayException(Operation.SHIPPING, "down"))
                .when(carrierGateway).cancelShipment("TRK-000001");

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001"))).isSameAs(failure);
    }

    @Test
    void neverStoresACancelledShipmentWhenARacingShipFailsToSave() {
        var version = new AtomicLong();
        var stored = new AtomicReference<>(OrderStatus.PLACED);
        when(orderRepository.findByOrderNumber(ORDER_NUMBER))
                .thenAnswer(invocation -> Optional.of(newOrder(stored.get())));
        // The first write fails for a reason of its own; a later one passes only the store's checks.
        var writes = new AtomicInteger();
        //STORE
        when(orderRepository.shippingVersion(ORDER_NUMBER)).thenAnswer(invocation -> version.get());
        when(orderRepository.storeShipment(any(), anyLong())).thenAnswer(invocation -> {
            if (writes.getAndIncrement() == 0) {
                throw new IllegalStateException("connection reset");
            }
            if (stored.get() != OrderStatus.PLACED || invocation.<Long>getArgument(1) != version.get()) {
                return false;
            }
            stored.set(OrderStatus.SHIPPED);
            return true;
        });
        doAnswer(invocation -> {
            if (stored.get() != OrderStatus.SHIPPED) {
                version.incrementAndGet();
                invocation.<Runnable>getArgument(2).run();
            }
            return null;
        }).when(orderRepository).releaseUnlessShippedWith(eq(ORDER_NUMBER), eq("TRK-000001"), any());
        //END
        var asked = new AtomicInteger();
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenAnswer(invocation -> {
            // A second ship runs from start to end while the first one holds the same shipment.
            if (asked.getAndIncrement() == 0) {
                assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                        .isInstanceOf(IllegalStateException.class);
            }
            return "TRK-000001";
        });

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class);

        verify(carrierGateway, atLeastOnce()).cancelShipment("TRK-000001");
        assertThat(stored.get()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void doesNotCancelAndLogsWhenTheStoredOrderCannotBeRead(CapturedOutput output) {
        var order = givenOrder(OrderStatus.PLACED);
        var failure = new IllegalStateException("database is down");
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.storeShipment(order, 0)).thenThrow(failure);
        doThrow(new IllegalStateException("no connection"))
                .when(orderRepository).releaseUnlessShippedWith(eq(ORDER_NUMBER), eq("TRK-000001"), any());

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001"))).isSameAs(failure);
        verify(carrierGateway, never()).cancelShipment(any());
        assertThat(output).contains("Could not release the carrier shipment TRK-000001 of order ORD-001");
    }

    @Test
    void leavesTheOrderPlacedWhenTheCarrierIsUnavailable() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER))
                .thenThrow(new CarrierGatewayException(Operation.SHIPPING, "down"));

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(CarrierGatewayException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        verify(orderRepository, never()).storeShipment(any(), anyLong());
    }

    @Test
    void reportsNotFoundWhenTheOrderDoesNotExist() {
        when(orderRepository.findByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.empty());

        var result = shipOrder.execute(new ShipOrderRequest("ORD-001"));

        assertThat(result.error()).isEqualTo(new UseCaseError.NotFound("Order", "ORD-001"));
        verifyNoInteractions(carrierGateway);
    }

    private void givenTheStoredOrderHasNoShipment() {
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(2).run();
            return null;
        }).when(orderRepository).releaseUnlessShippedWith(eq(ORDER_NUMBER), eq("TRK-000001"), any());
    }

    private Order givenOrder(OrderStatus status) {
        var order = newOrder(status);
        when(orderRepository.findByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.of(order));
        return order;
    }

    private static Order newOrder(OrderStatus status) {
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        return Order.restore(ORDER_NUMBER, Instant.parse("2025-06-15T10:00:00Z"), Country.of("US"),
                Sku.of("BOOK-123"), pricing, status, null);
    }
}

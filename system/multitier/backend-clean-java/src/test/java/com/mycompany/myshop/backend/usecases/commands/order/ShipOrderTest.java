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

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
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
        when(orderRepository.update(order)).thenReturn(true);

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
        verify(orderRepository, never()).update(any());
    }

    @Test
    void cancelsTheShipmentOfAnOrderThatStoppedBeingPlacedWhileTheCarrierWasAsked() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.update(order)).thenReturn(false);

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Order cannot be shipped in its current status");
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void keepsTheShipmentAnotherRequestAlreadyStoredOnTheOrder() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.update(order)).thenReturn(false);
        when(orderRepository.isShippedWith(ORDER_NUMBER, "TRK-000001")).thenReturn(true);

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(ValidationException.class);
        verify(carrierGateway, never()).cancelShipment(any());
    }

    @Test
    void cancelsTheShipmentWhenTheOrderCannotBeSaved() {
        var order = givenOrder(OrderStatus.PLACED);
        var failure = new IllegalStateException("database is down");
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.update(order)).thenThrow(failure);

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001"))).isSameAs(failure);
        verify(carrierGateway).cancelShipment("TRK-000001");
    }

    @Test
    void reportsTheSaveFailureWhenTheShipmentCannotBeCancelled() {
        var order = givenOrder(OrderStatus.PLACED);
        var failure = new IllegalStateException("database is down");
        when(carrierGateway.createShipment(ORDER_NUMBER)).thenReturn("TRK-000001");
        when(orderRepository.update(order)).thenThrow(failure);
        doThrow(new CarrierGatewayException(Operation.SHIPPING, "down"))
                .when(carrierGateway).cancelShipment("TRK-000001");

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001"))).isSameAs(failure);
    }

    @Test
    void leavesTheOrderPlacedWhenTheCarrierIsUnavailable() {
        var order = givenOrder(OrderStatus.PLACED);
        when(carrierGateway.createShipment(ORDER_NUMBER))
                .thenThrow(new CarrierGatewayException(Operation.SHIPPING, "down"));

        assertThatThrownBy(() -> shipOrder.execute(new ShipOrderRequest("ORD-001")))
                .isInstanceOf(CarrierGatewayException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        verify(orderRepository, never()).update(any());
    }

    @Test
    void reportsNotFoundWhenTheOrderDoesNotExist() {
        when(orderRepository.findByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.empty());

        var result = shipOrder.execute(new ShipOrderRequest("ORD-001"));

        assertThat(result.error()).isEqualTo(new UseCaseError.NotFound("Order", "ORD-001"));
        verifyNoInteractions(carrierGateway);
    }

    private Order givenOrder(OrderStatus status) {
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        var order = Order.restore(ORDER_NUMBER, Instant.parse("2025-06-15T10:00:00Z"), Country.of("US"),
                Sku.of("BOOK-123"), pricing, status, null);
        when(orderRepository.findByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.of(order));
        return order;
    }
}

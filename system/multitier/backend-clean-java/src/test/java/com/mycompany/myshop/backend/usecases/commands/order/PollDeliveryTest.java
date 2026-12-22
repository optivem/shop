package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.domain.entities.Order;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PollDeliveryTest {

    private static final OrderNumber ORDER_NUMBER = OrderNumber.of("ORD-001");
    private static final String TRACKING_NUMBER = "TRK-000001";
    private static final CurrentUser OWNER = new CurrentUser("customer-sub", "customer1", false);
    private static final CurrentUser OTHER_CUSTOMER = new CurrentUser("other-sub", "customer2", false);

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CarrierGateway carrierGateway;

    private PollDelivery pollDelivery;

    @BeforeEach
    void setUp() {
        pollDelivery = new PollDelivery(orderRepository, new ShipmentTracker(orderRepository, carrierGateway));
    }

    @Test
    void movesTheOrderToDeliveredOnceTheCarrierReportsIt() {
        givenShippedOrder(TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER)).thenReturn(ShipmentStatus.DELIVERED);

        assertThat(pollDelivery.execute(new PollDeliveryRequest("ORD-001", OWNER)).isOk()).isTrue();
        verify(orderRepository).deliverIfShipped(ORDER_NUMBER);
    }

    @Test
    void leavesAnOrderInTransitShipped() {
        givenShippedOrder(TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER)).thenReturn(ShipmentStatus.IN_TRANSIT);

        assertThat(pollDelivery.execute(new PollDeliveryRequest("ORD-001", OWNER)).isOk()).isTrue();
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void doesNotFailWhenTheCarrierIsUnavailable() {
        givenShippedOrder(TRACKING_NUMBER);
        when(carrierGateway.getShipmentStatus(TRACKING_NUMBER))
                .thenThrow(new CarrierGatewayException(Operation.TRACKING, "down"));

        assertThat(pollDelivery.execute(new PollDeliveryRequest("ORD-001", OWNER)).isOk()).isTrue();
        verify(orderRepository, never()).deliverIfShipped(any());
    }

    @Test
    void asksTheCarrierNothingWithoutAShippedOrder() {
        when(orderRepository.findShippedByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.empty());

        assertThat(pollDelivery.execute(new PollDeliveryRequest("ORD-001", OWNER)).isOk()).isTrue();
        verifyNoInteractions(carrierGateway);
    }

    @Test
    void asksTheCarrierNothingAboutAnotherCustomersOrder() {
        givenShippedOrder(TRACKING_NUMBER);

        assertThat(pollDelivery.execute(new PollDeliveryRequest("ORD-001", OTHER_CUSTOMER)).isOk()).isTrue();
        verifyNoInteractions(carrierGateway);
    }

    private void givenShippedOrder(String trackingNumber) {
        var status = OrderStatus.SHIPPED;
        var pricing = OrderPricing.price(Money.of("10.00"), 1, Rate.ONE, Rate.ZERO, Rate.of("0.10"));
        var order = Order.restore(ORDER_NUMBER, Instant.parse("2025-06-15T10:00:00Z"), Country.of("US"),
                Sku.of("BOOK-123"), pricing, status, null, "customer-sub", "customer1", null, trackingNumber);
        when(orderRepository.findShippedByOrderNumber(ORDER_NUMBER)).thenReturn(Optional.of(order));
    }
}

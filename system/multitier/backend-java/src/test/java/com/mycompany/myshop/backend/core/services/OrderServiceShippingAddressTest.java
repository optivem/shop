package com.mycompany.myshop.backend.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mycompany.myshop.backend.core.dtos.CurrentUser;
import com.mycompany.myshop.backend.core.dtos.ShippingAddress;
import com.mycompany.myshop.backend.core.entities.Address;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.ValidationException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The shipping address on an order: taxed by its country, stored trimmed, returned with the order. */
class OrderServiceShippingAddressTest extends OrderServiceTestBase {

    private static final CurrentUser CUSTOMER = new CurrentUser("customer-sub", "customer1", false);

    @Test
    void placeOrderWithShippingAddressTaxesByAddressCountryAndStoresTrimmedAddress() {
        givenNormalTime();
        givenProductExists("BOOK-123", new BigDecimal("50.00"));
        givenNoPromotion();
        givenNoDiscount();
        givenTaxRate("DE", new BigDecimal("0.19"));

        var request = buildRequest("BOOK-123", 1, "US");
        request.setShippingAddress(new ShippingAddress(" Ana ", "Novak", "Main St 1 ", "10115", "Berlin", " DE "));
        orderService.placeOrder(request, CUSTOMER);

        var captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        var order = captor.getValue();
        assertThat(order.getCountry()).isEqualTo("DE");
        assertThat(order.getTaxRate()).isEqualByComparingTo("0.19");
        assertThat(order.getTotalPrice()).isEqualByComparingTo("59.50");
        assertThat(order.getShippingAddress()).isEqualTo(new Address("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE"));
    }

    @Test
    void placeOrderWithoutShippingAddressStoresNoAddress() {
        givenNormalTime();
        givenProductExists("BOOK-123", new BigDecimal("10.00"));
        givenNoPromotion();
        givenNoDiscount();
        givenTaxRate("US", new BigDecimal("0.10"));

        orderService.placeOrder(buildRequest("BOOK-123", 1, "US"), CUSTOMER);

        var captor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        assertThat(captor.getValue().getShippingAddress()).isNull();
    }

    @Test
    void placeOrderWithUnknownShippingCountryReportsTheAddressField() {
        givenNormalTime();
        givenProductExists("BOOK-123", new BigDecimal("10.00"));
        givenNoPromotion();
        givenNoDiscount();
        when(taxGateway.getTaxDetails("XX")).thenReturn(Optional.empty());

        var request = buildRequest("BOOK-123", 1, null);
        request.setShippingAddress(new ShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "XX"));
        var thrown = catchThrowableOfType(ValidationException.class, () -> orderService.placeOrder(request, CUSTOMER));

        assertThat(thrown.getFieldName()).isEqualTo("shippingAddress.country");
        assertThat(thrown).hasMessage("Country does not exist: XX");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void getOrderReturnsTheShippingAddressOrNull() {
        var withAddress = placedOrder("ORD-001");
        withAddress.setShippingAddress(new Address("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE"));
        when(orderRepository.findByOrderNumber("ORD-001")).thenReturn(Optional.of(withAddress));
        when(orderRepository.findByOrderNumber("ORD-002")).thenReturn(Optional.of(placedOrder("ORD-002")));

        assertThat(orderService.getOrder("ORD-001", CUSTOMER).getShippingAddress())
                .isEqualTo(new ShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE"));
        assertThat(orderService.getOrder("ORD-002", CUSTOMER).getShippingAddress()).isNull();
    }

    private Order placedOrder(String orderNumber) {
        return new Order(
                orderNumber, NORMAL_TIME, "US", "BOOK-123", 1,
                new BigDecimal("10.00"), new BigDecimal("10.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"),
                new BigDecimal("0.10"), new BigDecimal("1.00"), new BigDecimal("11.00"),
                OrderStatus.PLACED, null, "customer-sub", "customer1"
        );
    }
}

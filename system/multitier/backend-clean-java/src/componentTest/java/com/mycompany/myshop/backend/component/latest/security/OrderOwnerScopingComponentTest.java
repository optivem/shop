package com.mycompany.myshop.backend.component.latest.security;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.backendtest.configuration.TestTokens;
import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.Country;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.OrderPricing;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.Rate;
import com.mycompany.myshop.backend.domain.values.Sku;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Who may open or cancel an order: its owner and an admin. Another customer's order answers 404, the
 * same as an order that does not exist, so its existence is not revealed.
 */
class OrderOwnerScopingComponentTest extends BaseComponentTest {

    private static final String OWN_ORDER = "ORD-OWN";
    private static final String OTHER_CUSTOMERS_ORDER = "ORD-OTHER";

    @Autowired
    private OrderRepository orders;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void saveOrders() {
        // Cancelling asks the clock first (the year-end blackout), so it answers an ordinary day.
        CLOCK.stubFor(get(urlPathEqualTo("/api/time"))
            .willReturn(okJson("{\"time\":\"2026-03-10T12:00:00Z\"}")));
        save(OWN_ORDER, TestTokens.CUSTOMER_SUBJECT);
        save(OTHER_CUSTOMERS_ORDER, TestTokens.OTHER_CUSTOMER_SUBJECT);
    }

    @Test
    void customerCanViewTheirOwnOrder() {
        assertThat(view(TestTokens.CUSTOMER_TOKEN, OWN_ORDER)).isEqualTo(HttpStatus.OK);
    }

    @Test
    void customerViewingAnotherCustomersOrderGetsNotFound() {
        assertThat(view(TestTokens.CUSTOMER_TOKEN, OTHER_CUSTOMERS_ORDER)).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void adminCanViewAnotherCustomersOrder() {
        assertThat(view(TestTokens.ADMIN_TOKEN, OTHER_CUSTOMERS_ORDER)).isEqualTo(HttpStatus.OK);
    }

    @Test
    void customerCancellingAnotherCustomersOrderGetsNotFound() {
        assertThat(cancel(TestTokens.CUSTOMER_TOKEN, OTHER_CUSTOMERS_ORDER)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status(OTHER_CUSTOMERS_ORDER)).isEqualTo(OrderStatus.PLACED.name());
    }

    @Test
    void adminCanCancelAnotherCustomersOrder() {
        assertThat(cancel(TestTokens.ADMIN_TOKEN, OTHER_CUSTOMERS_ORDER)).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(status(OTHER_CUSTOMERS_ORDER)).isEqualTo(OrderStatus.CANCELLED.name());
    }

    private HttpStatusCode view(String token, String orderNumber) {
        return rawClient().get().uri("/api/orders/{orderNumber}", orderNumber)
            .headers(headers -> headers.setBearerAuth(token))
            .exchange((request, response) -> response.getStatusCode());
    }

    private HttpStatusCode cancel(String token, String orderNumber) {
        return rawClient().post().uri("/api/orders/{orderNumber}/cancel", orderNumber)
            .headers(headers -> headers.setBearerAuth(token))
            .exchange((request, response) -> response.getStatusCode());
    }

    private String status(String orderNumber) {
        return jdbc.queryForObject("SELECT status FROM orders WHERE order_number = ?", String.class, orderNumber);
    }

    // The domain Order is saved first and its owner set afterwards, straight on the shared schema's
    // columns, so the seeding does not depend on how the application writes an owner.
    private void save(String orderNumber, String owner) {
        var pricing = new OrderPricing(
            Money.of("10.00"), 2, Money.of("20.00"),
            Rate.ZERO, Money.ZERO, Money.of("20.00"),
            Rate.of("0.10"), Money.of("2.00"), Money.of("22.00"));
        orders.add(Order.restore(
            OrderNumber.of(orderNumber), Instant.parse("2026-03-10T12:00:00Z"), Country.of("US"),
            Sku.of("BOOK-123"), pricing, OrderStatus.PLACED, null));
        jdbc.update("UPDATE orders SET owner = ?, owner_name = ? WHERE order_number = ?", owner, owner, orderNumber);
    }
}

package com.mycompany.myshop.backend.component.latest.security;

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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Whose orders the order history lists: a customer sees only the orders they placed, an admin sees
 * every customer's orders (and orders with no customer at all).
 */
class OrderHistoryScopingComponentTest extends BaseComponentTest {

    private static final String OTHER_CUSTOMERS_ORDER = "ORD-OTHER";
    private static final String UNOWNED_ORDER = "ORD-UNOWNED";

    @Autowired
    private OrderRepository orders;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void saveOtherOrders() {
        save(OTHER_CUSTOMERS_ORDER, TestTokens.OTHER_CUSTOMER_SUBJECT);
        save(UNOWNED_ORDER, null);
    }

    @Test
    void customerHistoryListsOnlyTheirOwnOrders() {
        scenario.when().placeOrder()
            .then().shouldSucceed();

        var history = browse(TestTokens.CUSTOMER_TOKEN);

        assertThat(orderNumbers(history))
            .hasSize(1)
            .doesNotContain(OTHER_CUSTOMERS_ORDER, UNOWNED_ORDER);
        assertThat(history.get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void adminHistoryListsEveryCustomersOrders() {
        var history = browse(TestTokens.ADMIN_TOKEN);

        assertThat(orderNumbers(history)).containsExactlyInAnyOrder(OTHER_CUSTOMERS_ORDER, UNOWNED_ORDER);
        assertThat(history.get("totalElements").asLong()).isEqualTo(2);
    }

    @Test
    void adminHistoryShowsTheCustomerOnEachOrder() {
        var history = browse(TestTokens.ADMIN_TOKEN);

        var customers = new ArrayList<String>();
        history.get("orders").forEach(order -> customers.add(
            order.get("orderNumber").asString() + "=" + (order.get("customer").isNull() ? null : order.get("customer").asString())));
        assertThat(customers).containsExactlyInAnyOrder(
            OTHER_CUSTOMERS_ORDER + "=" + TestTokens.OTHER_CUSTOMER_SUBJECT, UNOWNED_ORDER + "=null");
    }

    @Test
    void adminCustomerFilterListsOnlyThatCustomersOrders() {
        scenario.when().placeOrder()
            .then().shouldSucceed();

        var history = browse(TestTokens.ADMIN_TOKEN, "/api/orders?customer=" + TestTokens.OTHER_CUSTOMER_SUBJECT);

        assertThat(orderNumbers(history)).containsExactly(OTHER_CUSTOMERS_ORDER);
        assertThat(history.get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void customerCannotSeeAnotherCustomersOrdersThroughTheCustomerFilter() {
        scenario.when().placeOrder()
            .then().shouldSucceed();

        var history = browse(TestTokens.CUSTOMER_TOKEN, "/api/orders?customer=" + TestTokens.OTHER_CUSTOMER_SUBJECT);

        assertThat(orderNumbers(history))
            .hasSize(1)
            .doesNotContain(OTHER_CUSTOMERS_ORDER, UNOWNED_ORDER);
    }

    private JsonNode browse(String token) {
        return browse(token, "/api/orders");
    }

    private JsonNode browse(String token, String uri) {
        var response = rawClient().get().uri(uri)
            .headers(headers -> headers.setBearerAuth(token))
            .retrieve()
            .toEntity(String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private static List<String> orderNumbers(JsonNode history) {
        var numbers = new ArrayList<String>();
        history.get("orders").forEach(order -> numbers.add(order.get("orderNumber").asString()));
        return numbers;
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

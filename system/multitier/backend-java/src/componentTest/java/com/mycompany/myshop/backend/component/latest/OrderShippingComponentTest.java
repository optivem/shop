package com.mycompany.myshop.backend.component.latest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;

/** Shipping, delivering and tracking an order over HTTP, with the carrier stubbed. */
class OrderShippingComponentTest extends BaseComponentTest {

    private static final String ORDER_NUMBER = "ORD-001";
    private static final String TRACKING_NUMBER = "TRK-000001";
    private static final String ORDER_URL = "/api/orders/" + ORDER_NUMBER;
    private static final String SHIPMENTS_URL = "/api/shipments";
    private static final String SHIPMENT_URL = SHIPMENTS_URL + "/" + TRACKING_NUMBER;

    @Test
    void shippingAPlacedOrderStoresTheCarriersTrackingNumber() {
        givenOrder(OrderStatus.PLACED, null);
        carrierCreatesShipment(201, "{\"trackingNumber\":\"" + TRACKING_NUMBER + "\"}");

        var response = postAction("ship");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(storedOrder().getTrackingNumber()).isEqualTo(TRACKING_NUMBER);
        CARRIER.verify(1, postRequestedFor(urlEqualTo(SHIPMENTS_URL))
            .withRequestBody(equalToJson("{\"orderNumber\":\"" + ORDER_NUMBER + "\"}")));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PLACED", mode = EnumSource.Mode.EXCLUDE)
    void onlyAPlacedOrderCanBeShipped(OrderStatus status) {
        givenOrder(status, null);

        assertRejected(postAction("ship"), "Order cannot be shipped in its current status");
        CARRIER.verify(0, postRequestedFor(urlEqualTo(SHIPMENTS_URL)));
    }

    static Stream<String> unusableTrackingNumbers() {
        return Stream.of("null", "\" \"", "\"" + "T".repeat(256) + "\"");
    }

    @ParameterizedTest
    @MethodSource("unusableTrackingNumbers")
    void anUnusableTrackingNumberLeavesTheOrderPlaced(String trackingNumber) {
        givenOrder(OrderStatus.PLACED, null);
        carrierCreatesShipment(201, "{\"trackingNumber\":" + trackingNumber + "}");

        assertUnavailable(postAction("ship"), "Shipping is temporarily unavailable");
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void theLongestTrackingNumberThatFitsIsStored() {
        var longest = "T".repeat(255);
        givenOrder(OrderStatus.PLACED, null);
        carrierCreatesShipment(201, "{\"trackingNumber\":\"" + longest + "\"}");

        assertThat(postAction("ship").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(storedOrder().getTrackingNumber()).isEqualTo(longest);
    }

    @Test
    void aCarrierErrorLeavesTheOrderPlaced() {
        givenOrder(OrderStatus.PLACED, null);
        carrierCreatesShipment(400, "{\"trackingNumber\":\"" + TRACKING_NUMBER + "\"}");

        assertUnavailable(postAction("ship"), "Shipping is temporarily unavailable");
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void deliveringAPlacedOrderMarksItDelivered() {
        givenOrder(OrderStatus.PLACED, null);

        assertThat(postAction("deliver").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = "PLACED", mode = EnumSource.Mode.EXCLUDE)
    void onlyAPlacedOrderCanBeDeliveredByHand(OrderStatus status) {
        givenOrder(status, null);

        assertRejected(postAction("deliver"), "Order cannot be delivered in its current status");
    }

    @Test
    void aShippedOrderInTransitIsTrackedAndStaysShipped() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        carrierReports("IN_TRANSIT");

        var tracking = getJson(ORDER_URL + "/tracking");

        assertThat(tracking.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(text(tracking, "trackingNumber")).isEqualTo(TRACKING_NUMBER);
        assertThat(text(tracking, "status")).isEqualTo("IN_TRANSIT");
        assertThat(text(getJson(ORDER_URL), "status")).isEqualTo("SHIPPED");
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void viewingAnOrderTheCarrierDeliveredMovesItToDelivered() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        carrierReports("DELIVERED");

        var order = getJson(ORDER_URL);

        assertThat(text(order, "status")).isEqualTo("DELIVERED");
        assertThat(text(order, "trackingNumber")).isEqualTo(TRACKING_NUMBER);
        assertThat(storedOrder().getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void aDeliveredOrderIsTrackedWithoutAskingTheCarrier() {
        givenOrder(OrderStatus.DELIVERED, TRACKING_NUMBER);

        assertThat(text(getJson(ORDER_URL + "/tracking"), "status")).isEqualTo("DELIVERED");
        assertThat(CARRIER.getAllServeEvents()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PLACED", "DELIVERED"})
    void anOrderWithoutAShipmentCannotBeTracked(OrderStatus status) {
        givenOrder(status, null);

        assertRejected(getJson(ORDER_URL + "/tracking"), "Order has no shipment to track");
    }

    @Test
    void trackingIsUnavailableWhenTheCarrierDoesNotKnowTheShipmentButTheOrderStillShows() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        CARRIER.stubFor(get(urlEqualTo(SHIPMENT_URL)).willReturn(aResponse().withStatus(404)));

        assertUnavailable(getJson(ORDER_URL + "/tracking"), "Tracking is temporarily unavailable");
        assertThat(text(getJson(ORDER_URL), "status")).isEqualTo("SHIPPED");
    }

    @Test
    void trackingIsUnavailableWhenTheCarrierNamesNoStatus() {
        givenOrder(OrderStatus.SHIPPED, TRACKING_NUMBER);
        CARRIER.stubFor(get(urlEqualTo(SHIPMENT_URL)).willReturn(okJson("{\"status\":null}")));

        assertUnavailable(getJson(ORDER_URL + "/tracking"), "Tracking is temporarily unavailable");
    }

    @Test
    void anUnknownOrderCannotBeShipped() {
        var response = postAction("ship");

        assertProblem(response, HttpStatus.NOT_FOUND, "Resource Not Found", "Order " + ORDER_NUMBER + " does not exist.");
    }

    private void givenOrder(OrderStatus status, String trackingNumber) {
        var price = new BigDecimal("10.00");
        var zero = new BigDecimal("0.00");
        var order = new Order(ORDER_NUMBER, Instant.parse("2026-01-15T10:00:00Z"), "US", "SKU-1", 1, price, price,
            zero, zero, price, zero, zero, price, status, null, "customer-sub", "customer1");
        order.setTrackingNumber(trackingNumber);
        orderRepository.save(order);
    }

    private Order storedOrder() {
        return orderRepository.findByOrderNumber(ORDER_NUMBER).orElseThrow();
    }

    private static void carrierCreatesShipment(int status, String body) {
        CARRIER.stubFor(post(urlEqualTo(SHIPMENTS_URL)).willReturn(aResponse().withStatus(status).withBody(body)));
    }

    private static void carrierReports(String status) {
        CARRIER.stubFor(get(urlEqualTo(SHIPMENT_URL)).willReturn(okJson(
            "{\"trackingNumber\":\"" + TRACKING_NUMBER + "\",\"status\":\"" + status + "\"}")));
    }

    private ResponseEntity<JsonNode> postAction(String action) {
        return restClient.post().uri(ORDER_URL + "/" + action).retrieve().toEntity(JsonNode.class);
    }

    private ResponseEntity<JsonNode> getJson(String url) {
        return restClient.get().uri(url).retrieve().toEntity(JsonNode.class);
    }

    private static String text(ResponseEntity<JsonNode> response, String field) {
        return response.getBody().path(field).asString();
    }

    private static void assertRejected(ResponseEntity<JsonNode> response, String detail) {
        assertProblem(response, HttpStatus.UNPROCESSABLE_CONTENT, "Validation Error", detail);
    }

    private static void assertUnavailable(ResponseEntity<JsonNode> response, String detail) {
        assertProblem(response, HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable", detail);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
    }

    private static void assertProblem(ResponseEntity<JsonNode> response, HttpStatus status, String title, String detail) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(text(response, "title")).isEqualTo(title);
        assertThat(text(response, "detail")).isEqualTo(detail);
        assertThat(text(response, "type")).startsWith("https://");
        assertThat(text(response, "timestamp")).isNotEmpty();
    }
}

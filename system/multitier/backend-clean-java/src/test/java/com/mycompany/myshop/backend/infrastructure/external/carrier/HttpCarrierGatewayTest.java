package com.mycompany.myshop.backend.infrastructure.external.carrier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;
import com.mycompany.myshop.backend.infrastructure.external.ResilienceSettings;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException.Operation;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The carrier client, with the carrier scripted at the HTTP boundary. */
class HttpCarrierGatewayTest {

    private HttpServer carrier;
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private volatile int status;
    private volatile String responseBody;
    private final List<String> idempotencyKeys = new CopyOnWriteArrayList<>();
    // How many of the next requests the carrier leaves unanswered, so the client times out.
    private volatile int unanswered;
    private HttpCarrierGateway carrierGateway;

    @BeforeEach
    void startCarrier() throws IOException {
        carrier = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        carrier.createContext("/", exchange -> {
            var requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add((exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + requestBody).trim());
            idempotencyKeys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            if (unanswered > 0) {
                unanswered--;
                return;
            }
            var body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        carrier.start();
        var fastRetries = new ResilienceSettings(Duration.ofSeconds(1), Duration.ofSeconds(1),
                new ResilienceSettings.RetrySettings(2, Duration.ofMillis(1), 2.0, 0.5),
                ResilienceSettings.DEFAULTS.circuitBreaker());
        carrierGateway = new HttpCarrierGateway("http://127.0.0.1:" + carrier.getAddress().getPort() + "/carrier",
                ObservationRegistry.NOOP, fastRetries);
    }

    @AfterEach
    void stopCarrier() {
        carrier.stop(0);
    }

    private void carrierAnswers(int answerStatus, String body) {
        status = answerStatus;
        responseBody = body;
    }

    @Test
    void createShipmentSendsTheOrderNumberAndReturnsTheTrackingNumber() {
        carrierAnswers(201, """
                {"trackingNumber":"TRK-000001","orderNumber":"ORD-1","status":"IN_TRANSIT","depot":"BER"}""");

        var trackingNumber = carrierGateway.createShipment(OrderNumber.of("ORD-1"));

        assertThat(trackingNumber).isEqualTo("TRK-000001");
        assertThat(requests).containsExactly("POST /carrier/api/shipments {\"orderNumber\":\"ORD-1\"}");
    }

    @Test
    void createShipmentSendsTheOrderNumberAsTheIdempotencyKey() {
        carrierAnswers(201, "{\"trackingNumber\":\"TRK-000001\"}");

        carrierGateway.createShipment(OrderNumber.of("ORD-1"));

        assertThat(idempotencyKeys).containsExactly("ORD-1");
    }

    @Test
    void createShipmentThatTimedOutIsAskedAgainWithTheSameKey() {
        carrierAnswers(201, "{\"trackingNumber\":\"TRK-000001\"}");
        unanswered = 1;

        assertThat(carrierGateway.createShipment(OrderNumber.of("ORD-1"))).isEqualTo("TRK-000001");

        assertThat(idempotencyKeys).containsExactly("ORD-1", "ORD-1");
    }

    @Test
    void createShipmentThatTimesOutTwiceIsUnavailable() {
        carrierAnswers(201, "{}");
        unanswered = 2;

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.createShipment(OrderNumber.of("ORD-1")));

        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
        assertThat(requests).hasSize(2);
    }

    @Test
    void cancelShipmentAsksTheCarrierToCancelIt() {
        carrierAnswers(200, "{\"trackingNumber\":\"TRK-000001\",\"status\":\"CANCELLED\"}");

        carrierGateway.cancelShipment("TRK-000001");

        assertThat(requests).containsExactly("POST /carrier/api/shipments/TRK-000001/cancel");
    }

    @Test
    void cancelShipmentTheCarrierRefusesIsUnavailable() {
        carrierAnswers(409, "{\"message\":\"Shipment is already delivered\"}");

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.cancelShipment("TRK-000001"));

        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
    }

    @Test
    void createShipmentIsNotRetriedWhenTheCarrierFails() {
        carrierAnswers(503, "{}");

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.createShipment(OrderNumber.of("ORD-1")));

        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
        assertThat(requests).hasSize(1);
    }

    @Test
    void createShipmentWithTheCarrierUnreachableIsUnavailable() {
        carrier.stop(0);

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.createShipment(OrderNumber.of("ORD-1")));

        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"trackingNumber\":\" \"}", "null", "not json", ""})
    void createShipmentWithoutAUsableTrackingNumberIsUnavailable(String body) {
        carrierAnswers(201, body);

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.createShipment(OrderNumber.of("ORD-1")));

        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
    }

    @Test
    void createShipmentKeepsATrackingNumberAsLongAsTheColumn() {
        carrierAnswers(201, "{\"trackingNumber\":\"" + "T".repeat(255) + "\"}");

        assertThat(carrierGateway.createShipment(OrderNumber.of("ORD-1"))).isEqualTo("T".repeat(255));
    }

    @Test
    void createShipmentWithATrackingNumberTooLongToStoreIsUnavailable() {
        carrierAnswers(201, "{\"trackingNumber\":\"" + "T".repeat(256) + "\"}");

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.createShipment(OrderNumber.of("ORD-1")));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getOperation()).isEqualTo(Operation.SHIPPING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_TRANSIT", "DELIVERED"})
    void getShipmentStatusReturnsTheStatusTheCarrierReports(String reported) {
        carrierAnswers(200, "{\"trackingNumber\":\"TRK-000001\",\"orderNumber\":\"ORD-1\",\"status\":\"" + reported + "\"}");

        var shipmentStatus = carrierGateway.getShipmentStatus("TRK-000001");

        assertThat(shipmentStatus).isEqualTo(ShipmentStatus.valueOf(reported));
        assertThat(requests).containsExactly("GET /carrier/api/shipments/TRK-000001");
    }

    @Test
    void getShipmentStatusWithTheCarrierUnreachableIsUnavailable() {
        carrier.stop(0);

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.getShipmentStatus("TRK-000001"));

        assertThat(thrown.getOperation()).isEqualTo(Operation.TRACKING);
    }

    @Test
    void getShipmentStatusOfATrackingNumberTheCarrierDoesNotKnowIsUnavailable() {
        carrierAnswers(404, "{\"message\":\"Shipment not found\"}");

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.getShipmentStatus("TRK-000001"));

        assertThat(thrown.getOperation()).isEqualTo(Operation.TRACKING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":\"LOST\"}", "{\"status\":1}", "{\"status\":\"1\"}", "null", "not json", ""})
    void getShipmentStatusWithoutAKnownStatusIsUnavailable(String body) {
        carrierAnswers(200, body);

        var thrown = catchThrowableOfType(CarrierGatewayException.class, () -> carrierGateway.getShipmentStatus("TRK-000001"));

        assertThat(thrown.getOperation()).isEqualTo(Operation.TRACKING);
    }
}

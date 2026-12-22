package com.mycompany.myshop.backend.infrastructure.external.carrier;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException.Operation;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;
import com.mycompany.myshop.backend.infrastructure.external.GatewayHttpClient;
import com.mycompany.myshop.backend.infrastructure.external.ResilienceSettings;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
public class HttpCarrierGateway implements CarrierGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpCarrierGateway.class);

    // A status must be one of the names. By default a number would be read as a position in the enum, so a
    // nonsense answer could pass for a delivery.
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .build();

    // The length of the orders.tracking_number column.
    private static final int MAX_TRACKING_NUMBER_LENGTH = 255;

    private final String carrierUrl;
    private final ObservationRegistry observationRegistry;
    // Its own circuit breaker; creating a shipment is a POST, so it is never retried.
    private final GatewayHttpClient http;

    public HttpCarrierGateway(@Value("${carrier.url}") String carrierUrl, ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.carrierUrl = carrierUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("carrier", resilience);
    }

    // No usable answer (unreachable, an error status, a body we could not read or that names no
    // tracking number) is a CarrierGatewayException.
    @Override
    public String createShipment(OrderNumber orderNumber) {
        var url = carrierUrl + "/api/shipments";

        try {
            var body = OBJECT_MAPPER.writeValueAsString(new CarrierShipmentRequest(orderNumber.value()));
            var response = requestShipment(url, body, orderNumber.value());

            log.info("createShipment - status code was: {}", response.statusCode());

            if (response.statusCode() != 201) {
                throw unexpectedStatus(Operation.SHIPPING, url, response.statusCode(), response.body());
            }

            var shipment = OBJECT_MAPPER.readValue(response.body(), CarrierShipmentResponse.class);
            if (shipment == null || shipment.getTrackingNumber() == null || shipment.getTrackingNumber().isBlank()) {
                throw new CarrierGatewayException(Operation.SHIPPING,
                        "Carrier API returned no tracking number. URL: " + url + ". Response: " + response.body());
            }
            if (shipment.getTrackingNumber().length() > MAX_TRACKING_NUMBER_LENGTH) {
                throw new CarrierGatewayException(Operation.SHIPPING, "Carrier API returned a tracking number of "
                        + shipment.getTrackingNumber().length() + " characters, too long to store. URL: " + url);
            }
            return shipment.getTrackingNumber();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CarrierGatewayException(Operation.SHIPPING,
                    "Interrupted while creating a shipment at URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new CarrierGatewayException(Operation.SHIPPING, "Failed to create a shipment at URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    // A timeout does not say whether the carrier booked the shipment. Asking once more under the same
    // Idempotency-Key answers with that shipment, so its tracking number is not lost.
    private HttpResponse<String> requestShipment(String url, String body, String idempotencyKey)
            throws IOException, InterruptedException {
        var headers = Map.of("Idempotency-Key", idempotencyKey);
        try {
            return http.post(url, body, headers, observationRegistry);
        } catch (HttpTimeoutException e) {
            log.warn("createShipment timed out for order {}; asking again with the same key", idempotencyKey);
            return http.post(url, body, headers, observationRegistry);
        }
    }

    // Only the status code of the answer is read.
    @Override
    public void cancelShipment(String trackingNumber) {
        var url = carrierUrl + "/api/shipments/" + URLEncoder.encode(trackingNumber, StandardCharsets.UTF_8)
                + "/cancel";

        try {
            var response = http.post(url, "", observationRegistry);

            log.info("cancelShipment - status code was: {}", response.statusCode());

            if (response.statusCode() != 200) {
                throw unexpectedStatus(Operation.SHIPPING, url, response.statusCode(), response.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CarrierGatewayException(Operation.SHIPPING,
                    "Interrupted while cancelling a shipment at URL: " + url, e);
        } catch (IOException e) {
            throw new CarrierGatewayException(Operation.SHIPPING, "Failed to cancel a shipment at URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    // A tracking number the carrier does not know is no usable answer either: it gave us that number.
    @Override
    public ShipmentStatus getShipmentStatus(String trackingNumber) {
        var url = carrierUrl + "/api/shipments/" + URLEncoder.encode(trackingNumber, StandardCharsets.UTF_8);

        try {
            var response = http.get(url, observationRegistry);

            log.info("getShipmentStatus - status code was: {}", response.statusCode());

            if (response.statusCode() != 200) {
                throw unexpectedStatus(Operation.TRACKING, url, response.statusCode(), response.body());
            }

            var shipment = OBJECT_MAPPER.readValue(response.body(), CarrierShipmentResponse.class);
            if (shipment == null || shipment.getStatus() == null) {
                throw new CarrierGatewayException(Operation.TRACKING,
                        "Carrier API returned no shipment status. URL: " + url + ". Response: " + response.body());
            }
            return shipment.getStatus();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CarrierGatewayException(Operation.TRACKING,
                    "Interrupted while fetching a shipment from URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new CarrierGatewayException(Operation.TRACKING, "Failed to fetch a shipment from URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    private static CarrierGatewayException unexpectedStatus(Operation operation, String url, int status, String body) {
        return new CarrierGatewayException(operation,
                "Carrier API returned status " + status + ". URL: " + url + ". Response: " + body);
    }
}

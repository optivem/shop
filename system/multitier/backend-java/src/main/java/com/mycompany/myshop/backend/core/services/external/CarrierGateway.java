package com.mycompany.myshop.backend.core.services.external;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentRequest;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentResponse;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException.Operation;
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
public class CarrierGateway {

    private static final Logger log = LoggerFactory.getLogger(CarrierGateway.class);

    // A status must be one of the names. By default a number would be read as a position in the enum, so a
    // nonsense answer could pass for a delivery.
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .build();

    // The length of the orders.tracking_number column.
    private static final int MAX_TRACKING_NUMBER_LENGTH = 255;

    private final String carrierUrl;

    // Gives the outbound call a client span and a W3C traceparent header.
    private final ObservationRegistry observationRegistry;

    // Its own circuit breaker; creating a shipment is a POST, so it is never retried.
    private final GatewayHttpClient http;

    public CarrierGateway(
            @Value("${carrier.url}") String carrierUrl,
            ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.carrierUrl = carrierUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("carrier", resilience);
    }

    /**
     * Asks the carrier to ship the order and returns the new shipment, which always has a tracking
     * number. No usable answer (unreachable, an error status, a body that cannot be read or names no
     * tracking number) is a {@link CarrierUnavailableException}.
     */
    public CarrierShipmentResponse createShipment(String orderNumber) {
        var url = carrierUrl + "/api/shipments";

        try {
            var body = OBJECT_MAPPER.writeValueAsString(new CarrierShipmentRequest(orderNumber));
            var response = requestShipment(url, body, orderNumber);

            log.info("createShipment - status code was: {}", response.statusCode());

            if (response.statusCode() != 201) {
                throw unexpectedStatus(Operation.SHIPPING, url, response.statusCode(), response.body());
            }

            var shipment = OBJECT_MAPPER.readValue(response.body(), CarrierShipmentResponse.class);
            if (shipment == null || shipment.getTrackingNumber() == null || shipment.getTrackingNumber().isBlank()) {
                throw new CarrierUnavailableException(Operation.SHIPPING,
                        "Carrier API returned no tracking number. URL: " + url + ". Response: " + response.body());
            }
            if (shipment.getTrackingNumber().length() > MAX_TRACKING_NUMBER_LENGTH) {
                throw new CarrierUnavailableException(Operation.SHIPPING, "Carrier API returned a tracking number of "
                        + shipment.getTrackingNumber().length() + " characters, too long to store. URL: " + url);
            }
            return shipment;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CarrierUnavailableException(Operation.SHIPPING,
                    "Interrupted while creating a shipment at URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new CarrierUnavailableException(Operation.SHIPPING, "Failed to create a shipment at URL: " + url +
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

    // Cancels a shipment that no shipped order points to. Only the status code of the answer is read.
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
            throw new CarrierUnavailableException(Operation.SHIPPING,
                    "Interrupted while cancelling a shipment at URL: " + url, e);
        } catch (IOException e) {
            throw new CarrierUnavailableException(Operation.SHIPPING, "Failed to cancel a shipment at URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    /**
     * The shipment as the carrier reports it now, always with a status. No usable answer (unreachable, an
     * error status, a tracking number it does not know, a body that cannot be read) is a
     * {@link CarrierUnavailableException}.
     */
    public CarrierShipmentResponse getShipment(String trackingNumber) {
        var url = carrierUrl + "/api/shipments/" + URLEncoder.encode(trackingNumber, StandardCharsets.UTF_8);

        try {
            var response = http.get(url, observationRegistry);

            log.info("getShipment - status code was: {}", response.statusCode());

            if (response.statusCode() != 200) {
                throw unexpectedStatus(Operation.TRACKING, url, response.statusCode(), response.body());
            }

            var shipment = OBJECT_MAPPER.readValue(response.body(), CarrierShipmentResponse.class);
            if (shipment == null || shipment.getStatus() == null) {
                throw new CarrierUnavailableException(Operation.TRACKING,
                        "Carrier API returned no shipment status. URL: " + url + ". Response: " + response.body());
            }
            return shipment;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CarrierUnavailableException(Operation.TRACKING,
                    "Interrupted while fetching a shipment from URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new CarrierUnavailableException(Operation.TRACKING, "Failed to fetch a shipment from URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    private static CarrierUnavailableException unexpectedStatus(Operation operation, String url, int status, String body) {
        return new CarrierUnavailableException(operation,
                "Carrier API returned status " + status + ". URL: " + url + ". Response: " + body);
    }
}

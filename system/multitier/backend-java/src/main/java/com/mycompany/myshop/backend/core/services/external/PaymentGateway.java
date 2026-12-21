package com.mycompany.myshop.backend.core.services.external;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.backend.core.dtos.external.PaymentPayRequest;
import com.mycompany.myshop.backend.core.dtos.external.PaymentPayResponse;
import com.mycompany.myshop.backend.core.exceptions.PaymentUnavailableException;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;

@Service
public class PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(PaymentGateway.class);
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final String paymentUrl;

    // Gives the outbound call a client span and a W3C traceparent header.
    private final ObservationRegistry observationRegistry;

    // Its own circuit breaker; a payment is a POST, so it is never retried.
    private final GatewayHttpClient http;

    public PaymentGateway(String paymentUrl) {
        this(paymentUrl, ResilienceSettings.DEFAULTS);
    }

    public PaymentGateway(String paymentUrl, ResilienceSettings resilience) {
        this(paymentUrl, ObservationRegistry.NOOP, resilience);
    }

    @Autowired
    public PaymentGateway(@Value("${payment.url}") String paymentUrl, ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.paymentUrl = paymentUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("payment", resilience);
    }

    /**
     * Asks the payment provider to take {@code amount}. Approved and declined are both answers and are
     * returned; no answer (unreachable, an error status, a body that cannot be read) is a
     * {@link PaymentUnavailableException}. The token is passed on unchanged and never logged.
     */
    public PaymentPayResponse pay(BigDecimal amount, String paymentToken) {
        var url = paymentUrl + "/api/payments";
        if (log.isInfoEnabled()) {
            log.info("pay - url: {}", url.replaceAll("[\r\n]", "_"));
        }

        try {
            var body = OBJECT_MAPPER.writeValueAsString(new PaymentPayRequest(amount, paymentToken));
            var response = http.post(url, body, observationRegistry);

            log.info("pay - status code was: {}", response.statusCode());

            if (response.statusCode() != 200) {
                throw new PaymentUnavailableException("Payment API returned status " + response.statusCode() +
                        ". URL: " + url + ". Response: " + response.body());
            }

            return OBJECT_MAPPER.readValue(response.body(), PaymentPayResponse.class);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PaymentUnavailableException("Interrupted while taking a payment at URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new PaymentUnavailableException("Failed to take a payment at URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}

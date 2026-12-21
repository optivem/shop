package com.mycompany.myshop.backend.infrastructure.external.payment;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.backend.domain.gateways.PaymentGateway;
import com.mycompany.myshop.backend.domain.gateways.PaymentGatewayException;
import com.mycompany.myshop.backend.domain.values.Money;
import com.mycompany.myshop.backend.domain.values.Payment;
import com.mycompany.myshop.backend.infrastructure.external.GatewayHttpClient;
import com.mycompany.myshop.backend.infrastructure.external.ResilienceSettings;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class HttpPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpPaymentGateway.class);
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    private static final String APPROVED = "APPROVED";

    private final String paymentUrl;
    private final ObservationRegistry observationRegistry;
    // Its own circuit breaker; a payment is a POST, so it is never retried.
    private final GatewayHttpClient http;

    public HttpPaymentGateway(String paymentUrl) {
        this(paymentUrl, ResilienceSettings.DEFAULTS);
    }

    public HttpPaymentGateway(String paymentUrl, ResilienceSettings resilience) {
        this(paymentUrl, ObservationRegistry.NOOP, resilience);
    }

    @Autowired
    public HttpPaymentGateway(@Value("${payment.url}") String paymentUrl, ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.paymentUrl = paymentUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("payment", resilience);
    }

    // Approved and declined are both answers; no answer (unreachable, an error status, a body we could
    // not read) is a PaymentGatewayException. The token goes to the provider unchanged and is never logged.
    @Override
    public Payment pay(Money amount, String paymentToken) {
        var url = paymentUrl + "/api/payments";
        if (log.isInfoEnabled()) {
            log.info("pay - url: {}", url.replaceAll("[\r\n]", "_"));
        }

        try {
            var body = OBJECT_MAPPER.writeValueAsString(new PaymentPayRequest(amount.amount(), paymentToken));
            var response = http.post(url, body, observationRegistry);

            log.info("pay - status code was: {}", response.statusCode());

            if (response.statusCode() != 200) {
                throw new PaymentGatewayException("Payment API returned status " + response.statusCode() +
                        ". URL: " + url + ". Response: " + response.body());
            }

            var result = OBJECT_MAPPER.readValue(response.body(), PaymentPayResponse.class);
            return APPROVED.equals(result.getStatus())
                    ? Payment.approved(result.getPaymentReference())
                    : Payment.declined();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PaymentGatewayException("Interrupted while taking a payment at URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new PaymentGatewayException("Failed to take a payment at URL: " + url +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}

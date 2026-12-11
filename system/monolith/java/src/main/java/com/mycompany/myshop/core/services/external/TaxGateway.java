package com.mycompany.myshop.core.services.external;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.core.dtos.external.TaxDetailsResponse;
import com.mycompany.myshop.core.exceptions.TaxGatewayException;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Optional;

@Service
public class TaxGateway {

    private static final Logger log = LoggerFactory.getLogger(TaxGateway.class);
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final String taxUrl;

    // Gives the outbound call a client span and a W3C traceparent header.
    private final ObservationRegistry observationRegistry;

    // Built once per gateway, so the ERP, Clock and Tax each get their own circuit breaker.
    private final GatewayHttpClient http;

    public TaxGateway(
            @Value("${tax.url}") String taxUrl,
            ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.taxUrl = taxUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("tax", resilience);
    }

    public Optional<TaxDetailsResponse> getTaxDetails(String country) {
        var url = taxUrl + "/api/countries/" + country;
        if (log.isInfoEnabled()) {
            log.info("getTaxDetails - url: {}", url.replaceAll("[\r\n]", "_"));
        }

        try {
            var response = http.get(url, observationRegistry);

            log.info("getTaxDetails - status code was: {}", response.statusCode());

            if (response.statusCode() == 404) {
                log.info("getTaxDetails - status code was 404");
                return Optional.empty();  // Country not found
            }

            if (response.statusCode() != 200) {
                throw new TaxGatewayException("Tax API returned status " + response.statusCode() +
                        " for country: " + country + ". URL: " + url + ". Response: " + response.body());
            }

            var result = OBJECT_MAPPER.readValue(response.body(), TaxDetailsResponse.class);
            return Optional.of(result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TaxGatewayException("Interrupted while fetching tax details for country: " + country +
                    " from URL: " + url, e);
        } catch (IOException | JacksonException e) {
            throw new TaxGatewayException("Failed to fetch tax details for country: " + country +
                    " from URL: " + url + ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}

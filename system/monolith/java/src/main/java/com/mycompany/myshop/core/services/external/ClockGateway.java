package com.mycompany.myshop.core.services.external;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.core.dtos.external.ClockGetTimeResponse;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class ClockGateway {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final String externalSystemMode;
    private final String clockUrl;

    // Gives the outbound call a client span and a W3C traceparent header.
    private final ObservationRegistry observationRegistry;

    // Built once per gateway, so the ERP, Clock and Tax each get their own circuit breaker.
    private final GatewayHttpClient http;

    public ClockGateway(
            @Value("${external.system-mode}") String externalSystemMode,
            @Value("${clock.url}") String clockUrl,
            ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.externalSystemMode = externalSystemMode;
        this.clockUrl = clockUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("clock", resilience);
    }

    public Instant getCurrentTime() {
        if ("real".equals(externalSystemMode)) {
            return Instant.now();
        } else if ("stub".equals(externalSystemMode)) {
            return getStubTime();
        } else {
            throw new IllegalStateException("Unknown external system mode: " + externalSystemMode);
        }
    }

    private Instant getStubTime() {
        try {
            var url = clockUrl + "/api/time";
            var response = http.get(url, observationRegistry);

            if (response.statusCode() != 200) {
                throw new IllegalStateException("Clock API returned status " + response.statusCode()
                        + ". URL: " + url + ". Response: " + response.body());
            }

            var clockResponse = OBJECT_MAPPER.readValue(response.body(), ClockGetTimeResponse.class);
            return clockResponse.getTime();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Failed to fetch current time from URL: " + clockUrl
                    + ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch current time from URL: " + clockUrl
                    + ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}

package com.mycompany.myshop.backend.infrastructure.external.clock;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import com.mycompany.myshop.backend.domain.gateways.ClockGateway;
import com.mycompany.myshop.backend.domain.gateways.ClockGatewayException;
import com.mycompany.myshop.backend.infrastructure.external.GatewayHttpClient;
import com.mycompany.myshop.backend.infrastructure.external.ResilienceSettings;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Instant;

@Service
public class HttpClockGateway implements ClockGateway {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final String externalSystemMode;
    private final String clockUrl;
    private final ObservationRegistry observationRegistry;
    private final GatewayHttpClient http;

    public HttpClockGateway(String externalSystemMode, String clockUrl) {
        this(externalSystemMode, clockUrl, ResilienceSettings.DEFAULTS);
    }

    public HttpClockGateway(String externalSystemMode, String clockUrl, ResilienceSettings resilience) {
        this(externalSystemMode, clockUrl, ObservationRegistry.NOOP, resilience);
    }

    @Autowired
    public HttpClockGateway(
            @Value("${external.system-mode}") String externalSystemMode,
            @Value("${clock.url}") String clockUrl,
            ObservationRegistry observationRegistry,
            ResilienceSettings resilience) {
        this.externalSystemMode = externalSystemMode;
        this.clockUrl = clockUrl;
        this.observationRegistry = observationRegistry;
        this.http = new GatewayHttpClient("clock", resilience);
    }

    @Override
    public Instant getCurrentTime() {
        if ("real".equals(externalSystemMode)) {
            return Instant.now();
        } else if ("stub".equals(externalSystemMode)) {
            return getStubTime();
        } else {
            // Misconfiguration, not a gateway failure: IllegalStateException is the right signal
            // here precisely because ClockGatewayException is not. Do not "unify" this one.
            throw new IllegalStateException("Unknown external system mode: " + externalSystemMode);
        }
    }

    private Instant getStubTime() {
        try {
            var url = clockUrl + "/api/time";
            var response = http.get(url, observationRegistry);

            if (response.statusCode() != 200) {
                throw new ClockGatewayException("Clock API returned status " + response.statusCode() +
                        ". URL: " + url + ". Response: " + response.body());
            }

            var clockResponse = OBJECT_MAPPER.readValue(response.body(), ClockGetTimeResponse.class);
            return clockResponse.getTime();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClockGatewayException("Interrupted while fetching current time from URL: " + clockUrl, e);
        } catch (IOException | JacksonException e) {
            throw new ClockGatewayException("Failed to fetch current time from URL: " + clockUrl +
                    ". Error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }
}

package com.mycompany.myshop.backend.component.legacy.smoke.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * "Before" of the SUT-side driver refactor: the harness canary driven by raw, inlined
 * {@code restTemplate}. Proves the in-process component-test harness itself boots and serves,
 * independent of any feature scenario — random port (real socket), Testcontainers Postgres migrated
 * and reachable, HTTP round-trips work — with no compose. The {@code latest/} twin makes the same
 * assertion through the shared {@code backend} DSL.
 *
 * <p>Hits the dedicated liveness endpoint ({@code GET /health}) rather than a feature endpoint, so
 * the canary depends only on the harness being up. Because it drives the SUT with raw
 * {@code restTemplate} rather than the DSL, this twin is the dependency-light canary: when it is red,
 * the failure is infrastructure (Flyway migration, {@code @ServiceConnection}, WireMock wiring), not
 * the DSL. The same harness is reused by the Pact provider-verification test, so this also guards
 * that foundation.
 */
class MyShopSmokeTest extends BaseComponentTest {

    @Test
    void bootsInProcessAndServesHttp() {
        var response = restClient.get().uri("/health").retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("UP");
    }
}

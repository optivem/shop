package com.mycompany.myshop.testkit.driver.adapter.external.identity.client;

import com.mycompany.myshop.testkit.common.Result;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * A realm's public endpoints, which need no sign-in. Separate from {@link KeycloakAdminClient}, so checking
 * that Keycloak is up never needs admin credentials.
 */
public class KeycloakRealmClient {
    private static final int MAX_BODY_IN_MESSAGE = 300;
    // A scale-to-zero Keycloak can answer the wake-up probe and still time out a request seconds later while it settles.
    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_PAUSE = Duration.ofSeconds(5);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String baseUrl;
    private final String realm;

    public KeycloakRealmClient(String keycloakBaseUrl, String realm) {
        this.realm = realm;
        this.baseUrl = keycloakBaseUrl.endsWith("/")
                ? keycloakBaseUrl.substring(0, keycloakBaseUrl.length() - 1)
                : keycloakBaseUrl;
    }

    /**
     * The realm's OpenID discovery document answers 200 once Keycloak has finished bootstrapping and serves the
     * realm; during the bootstrap it answers 503. A timeout, a connection failure or a 503 is retried, up to
     * {@link #MAX_ATTEMPTS} attempts.
     */
    public Result<Void, String> checkHealth() {
        Attempt attempt = attemptHealthCheck();
        for (int i = 1; i < MAX_ATTEMPTS && attempt.retryable(); i++) {
            try {
                Thread.sleep(RETRY_PAUSE.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return attempt.result();
            }
            attempt = attemptHealthCheck();
        }
        return attempt.result();
    }

    private record Attempt(Result<Void, String> result, boolean retryable) {
    }

    private Attempt attemptHealthCheck() {
        var url = baseUrl + "/realms/" + realm + "/.well-known/openid-configuration";
        var request = HttpRequest.newBuilder().uri(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build();
        try {
            var response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return new Attempt(Result.success(), false);
            }
            var hint = response.statusCode() == 503 ? " (503: Keycloak is still bootstrapping)" : "";
            return new Attempt(Result.failure("Keycloak realm " + realm + " at " + url + " answered HTTP "
                    + response.statusCode() + hint + ": " + truncate(response.body())), response.statusCode() == 503);
        } catch (IOException e) {
            return new Attempt(Result.failure("Keycloak at " + url + " could not be reached after " + MAX_ATTEMPTS
                    + " attempts: " + e), true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Attempt(Result.failure("Interrupted while checking Keycloak at " + url), false);
        }
    }

    private static String truncate(String body) {
        return body.length() <= MAX_BODY_IN_MESSAGE ? body : body.substring(0, MAX_BODY_IN_MESSAGE) + "...";
    }
}

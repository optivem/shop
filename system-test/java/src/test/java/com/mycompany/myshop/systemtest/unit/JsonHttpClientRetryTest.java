package com.mycompany.myshop.systemtest.unit;

import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.JsonHttpClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("unit")
class JsonHttpClientRetryTest {

    private static final String PLATFORM_PAGE = "<html><body>502. That's an error. Please try again in 30 seconds.</body></html>";
    private static final String APP_PROBLEM = "{\"status\":502,\"detail\":\"Upstream failed\"}";

    private record Reply(int status, String contentType, String body) {
    }

    static class TestError {
        public String detail;
        public Integer status;
        public String message;
    }

    private final Deque<Reply> replies = new ArrayDeque<>();
    private final AtomicInteger hits = new AtomicInteger();
    private HttpServer server;

    private JsonHttpClient<TestError> startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            var reply = replies.size() > 1 ? replies.poll() : replies.peek();
            var bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", reply.contentType());
            exchange.getResponseHeaders().add("Retry-After", "0");
            exchange.sendResponseHeaders(reply.status(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return new JsonHttpClient<>("http://127.0.0.1:" + server.getAddress().getPort(), TestError.class);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void platformErrorPageIsRetried() throws IOException {
        replies.add(new Reply(502, "text/html; charset=UTF-8", PLATFORM_PAGE));
        replies.add(new Reply(200, "application/json", "{\"id\":\"1\"}"));

        try (var client = startServer()) {
            var result = client.get("/orders/1", Map.class);

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getValue()).containsEntry("id", "1");
            assertThat(hits.get()).isEqualTo(2);
        }
    }

    @Test
    void appErrorIsNotRetried() throws IOException {
        replies.add(new Reply(502, "application/problem+json", APP_PROBLEM));

        try (var client = startServer()) {
            var result = client.get("/orders/1", Map.class);

            assertThat(result.isFailure()).isTrue();
            assertThat(result.getError().detail).isEqualTo("Upstream failed");
            assertThat(hits.get()).isEqualTo(1);
        }
    }

    @Test
    void persistentPlatformErrorFailsNamingThePlatformErrorAndStatus() throws IOException {
        replies.add(new Reply(503, "text/html", PLATFORM_PAGE));

        try (var client = startServer()) {
            assertThatThrownBy(() -> client.post("/orders", Map.of("sku", "A"), Map.class))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Platform error: HTTP 503")
                    .hasMessageNotContaining("deserialize");
            assertThat(hits.get()).isEqualTo(3);
        }
    }
}

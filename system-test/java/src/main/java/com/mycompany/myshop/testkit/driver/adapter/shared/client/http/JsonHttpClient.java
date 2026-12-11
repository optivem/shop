package com.mycompany.myshop.testkit.driver.adapter.shared.client.http;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

public class JsonHttpClient<E> implements AutoCloseable {
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String APPLICATION_JSON = "application/json";
    private static final String RETRY_AFTER = "Retry-After";
    private static final Set<Integer> PLATFORM_ERROR_STATUSES = Set.of(502, 503, 504);
    private static final int MAX_PLATFORM_RETRIES = 2;
    private static final Duration PLATFORM_RETRY_BACKOFF = Duration.ofSeconds(3);
    private static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);
    private static final int MAX_LOGGED_BODY = 500;
    private static final ObjectMapper PLATFORM_CHECK_MAPPER = new ObjectMapper();
    private static final ExecutorService VIRTUAL_THREAD_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient;
    private final String baseUrl;
    private final Class<E> errorType;
    private final AtomicReference<BearerTokenSource> bearerTokenSource = new AtomicReference<>();

    public JsonHttpClient(HttpClient httpClient, String baseUrl, Class<E> errorType, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.baseUrl = baseUrl;
        this.errorType = errorType;
        this.objectMapper = objectMapper;
    }

    public JsonHttpClient(String baseUrl, Class<E> errorType) {
        this(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build(), baseUrl, errorType, createObjectMapper());
    }

    private static ObjectMapper createObjectMapper() {
        var mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        // Enable case-insensitive property binding
        mapper.setConfig(mapper.getDeserializationConfig()
                .with(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES));
        return mapper;
    }

    public void setBearerTokenSource(BearerTokenSource bearerTokenSource) {
        this.bearerTokenSource.set(bearerTokenSource);
    }

    @Override
    public void close() {
        Closer.close(httpClient);
    }

    // GET Methods

    public <T> Result<T, E> get(String path, Class<T> responseType) {
        var httpResponse = doGet(path);
        return getResultOrFailure(httpResponse, responseType);
    }

    public Result<Void, E> get(String path) {
        var httpResponse = doGet(path);
        return getResultOrFailure(httpResponse, Void.class);
    }

    /**
     * GETs a non-JSON resource such as an image. The URL is resolved against the base URL the way a browser
     * resolves a link, so a root-relative URL ("/erp/images/X.jpg") keeps only the base URL's scheme and host.
     */
    public Result<BinaryResponse, E> getBinary(String url) {
        var httpRequest = requestBuilder(resolveUri(url))
                .GET()
                .build();
        var httpResponse = sendRequest(httpRequest, HttpResponse.BodyHandlers.ofByteArray());

        if (!isSuccessStatusCode(httpResponse.statusCode())) {
            var body = new String(httpResponse.body(), StandardCharsets.UTF_8);
            if (body.isBlank()) {
                return Result.failure(createEmptyBodyError(httpResponse.statusCode()));
            }
            return Result.failure(readResponse(body, errorType));
        }

        var contentType = httpResponse.headers().firstValue(CONTENT_TYPE).orElse(null);
        return Result.success(new BinaryResponse(contentType, httpResponse.body()));
    }
    
    // POST Methods
    
    public <T> Result<T, E> post(String path, Object request, Class<T> responseType) {
        var httpResponse = doPost(path, request);
        return getResultOrFailure(httpResponse, responseType);
    }
    
    public <T> Result<T, E> post(String path, Object request, Map<String, String> headers, Class<T> responseType) {
        var httpResponse = doPost(path, request, headers);
        return getResultOrFailure(httpResponse, responseType);
    }

    public Result<Void, E> post(String path, Object request) {
        var httpResponse = doPost(path, request);
        return getResultOrFailure(httpResponse, Void.class);
    }

    public <T> Result<T, E> post(String path, Class<T> responseType) {
        var httpResponse = doPost(path);
        return getResultOrFailure(httpResponse, responseType);
    }

    public Result<Void, E> post(String path) {
        var httpResponse = doPost(path);
        return getResultOrFailure(httpResponse, Void.class);
    }

    // PUT Methods

    public <T> Result<T, E> put(String path, Object request, Class<T> responseType) {
        var httpResponse = doPut(path, request);
        return getResultOrFailure(httpResponse, responseType);
    }

    public Result<Void, E> put(String path, Object request) {
        var httpResponse = doPut(path, request);
        return getResultOrFailure(httpResponse, Void.class);
    }

    // DELETE Methods

    public <T> Result<T, E> delete(String path, Class<T> responseType) {
        var httpResponse = doDelete(path);
        return getResultOrFailure(httpResponse, responseType);
    }

    public Result<Void, E> delete(String path) {
        var httpResponse = doDelete(path);
        return getResultOrFailure(httpResponse, Void.class);
    }

    // Private helper methods

    private URI getUri(String path) {
        try {
            return new URI(baseUrl + path);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Failed to create URI for path: " + path, ex);
        }
    }

    private URI resolveUri(String url) {
        try {
            return new URI(baseUrl).resolve(url);
        } catch (URISyntaxException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Failed to resolve URL '" + url + "' against base URL: " + baseUrl, ex);
        }
    }

    private HttpRequest.Builder requestBuilder(URI uri) {
        var builder = HttpRequest.newBuilder().uri(uri);
        var source = bearerTokenSource.get();
        var token = source == null ? null : source.tokenFor();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private HttpResponse<String> doGet(String path) {
        var uri = getUri(path);
        var httpRequest = requestBuilder(uri)
                .GET()
                .build();

        return sendRequest(httpRequest);
    }

    private HttpResponse<String> doPost(String path, Object request) {
        return doPost(path, request, Map.of());
    }

    private HttpResponse<String> doPost(String path, Object request, Map<String, String> headers) {
        var uri = getUri(path);
        var jsonBody = serializeRequest(request);

        var builder = requestBuilder(uri)
                .header(CONTENT_TYPE, APPLICATION_JSON);
        headers.forEach(builder::header);
        var httpRequest = builder
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return sendRequest(httpRequest);
    }

    private HttpResponse<String> doPost(String path) {
        var uri = getUri(path);

        var httpRequest = requestBuilder(uri)
                .header(CONTENT_TYPE, APPLICATION_JSON)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        return sendRequest(httpRequest);
    }

    private HttpResponse<String> doPut(String path, Object request) {
        var uri = getUri(path);
        var jsonBody = serializeRequest(request);

        var httpRequest = requestBuilder(uri)
                .header(CONTENT_TYPE, APPLICATION_JSON)
                .PUT(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return sendRequest(httpRequest);
    }

    private HttpResponse<String> doDelete(String path) {
        var uri = getUri(path);

        var httpRequest = requestBuilder(uri)
                .DELETE()
                .build();

        return sendRequest(httpRequest);
    }

    private HttpResponse<String> sendRequest(HttpRequest httpRequest) {
        return sendRequest(httpRequest, HttpResponse.BodyHandlers.ofString());
    }

    private <B> HttpResponse<B> sendRequest(HttpRequest httpRequest, HttpResponse.BodyHandler<B> bodyHandler) {
        for (var retry = 0; ; retry++) {
            var httpResponse = sendOnce(httpRequest, bodyHandler);
            if (!isPlatformError(httpResponse)) {
                return httpResponse;
            }
            var label = httpRequest.method() + " " + httpRequest.uri();
            if (retry >= MAX_PLATFORM_RETRIES) {
                throw new IllegalStateException("Platform error: HTTP " + httpResponse.statusCode() + " from " + label
                        + " persisted after " + MAX_PLATFORM_RETRIES + " retries (not the app's JSON response). Response body: "
                        + truncate(bodyAsString(httpResponse.body())));
            }
            var delay = retryDelay(httpResponse.headers().firstValue(RETRY_AFTER).orElse(null), retry + 1);
            System.err.println("[JsonHttpClient] platform error HTTP " + httpResponse.statusCode() + " from " + label
                    + ", retry " + (retry + 1) + "/" + MAX_PLATFORM_RETRIES + " in " + delay.toMillis() + " ms");
            sleep(delay);
        }
    }

    // A 502/503/504 whose body is not the app's JSON is a platform error page (load balancer, front end).
    private static boolean isPlatformError(int statusCode, String contentType, String body) {
        if (!PLATFORM_ERROR_STATUSES.contains(statusCode)) {
            return false;
        }
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("json")
                || body == null || body.isBlank()) {
            return true;
        }
        try {
            PLATFORM_CHECK_MAPPER.readTree(body);
            return false;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return true;
        }
    }

    // Retry-After (seconds or HTTP date) wins over the backoff; capped so a test never hangs.
    private static Duration retryDelay(String retryAfter, int retryNumber) {
        var delay = PLATFORM_RETRY_BACKOFF.multipliedBy(retryNumber);
        if (retryAfter != null && !retryAfter.isBlank()) {
            delay = parseRetryAfter(retryAfter.trim(), delay);
        }
        if (delay.isNegative()) {
            return Duration.ZERO;
        }
        return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
    }

    private static Duration parseRetryAfter(String retryAfter, Duration fallback) {
        try {
            return Duration.ofSeconds(Long.parseLong(retryAfter));
        } catch (NumberFormatException e) {
            return parseHttpDate(retryAfter, fallback);
        }
    }

    private static Duration parseHttpDate(String retryAfter, Duration fallback) {
        try {
            return Duration.between(Instant.now(), ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME));
        } catch (DateTimeParseException ignored) {
            return fallback; // unparseable Retry-After: keep the backoff
        }
    }

    private static boolean isPlatformError(HttpResponse<?> httpResponse) {
        if (!PLATFORM_ERROR_STATUSES.contains(httpResponse.statusCode())) {
            return false;
        }
        return isPlatformError(httpResponse.statusCode(),
                httpResponse.headers().firstValue(CONTENT_TYPE).orElse(null),
                bodyAsString(httpResponse.body()));
    }

    private static String bodyAsString(Object body) {
        if (body instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return body == null ? null : body.toString();
    }

    private static String truncate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() > MAX_LOGGED_BODY ? body.substring(0, MAX_LOGGED_BODY) + "..." : body;
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry a platform error", e);
        }
    }

    private <B> HttpResponse<B> sendOnce(HttpRequest httpRequest, HttpResponse.BodyHandler<B> bodyHandler) {
        try {
            // Execute HTTP request on virtual thread for non-blocking I/O
            return VIRTUAL_THREAD_EXECUTOR.submit(() ->
                    httpClient.send(httpRequest, bodyHandler)
            ).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Failed to send HTTP request", e);
        } catch (ExecutionException e) {
            var cause = e.getCause();
            throw new IllegalStateException("Failed to send HTTP request", cause != null ? cause : e);
        }
    }

    private String serializeRequest(Object request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize request object", ex);
        }
    }

    private <T> T readResponse(HttpResponse<String> httpResponse, Class<T> responseType) {
        return readResponse(httpResponse.body(), responseType);
    }

    private <T> T readResponse(String responseBody, Class<T> responseType) {
        try {
            return objectMapper.readValue(responseBody, responseType);
        } catch (com.fasterxml.jackson.core.JsonParseException ex) {
            var fallback = tryCreateErrorFromBody(responseType, responseBody, ex);
            if (fallback != null) {
                return fallback;
            }
            throw new IllegalStateException("Failed to deserialize response to " + responseType.getSimpleName() + ". Response body: " + responseBody, ex);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize response to " + responseType.getSimpleName(), ex);
        }
    }

    @SuppressWarnings("java:S3011") // Reflection needed for error response fallback when JSON parsing fails
    private <T> T tryCreateErrorFromBody(Class<T> responseType, String responseBody, com.fasterxml.jackson.core.JsonParseException ex) {
        try {
            var constructor = responseType.getDeclaredConstructor();
            constructor.setAccessible(true);
            var instance = constructor.newInstance();
            var messageField = responseType.getDeclaredField("message");
            messageField.setAccessible(true);
            messageField.set(instance, responseBody);
            return instance;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    @SuppressWarnings("java:S3011") // Reflection needed to build an error from a body-less response
    private E createEmptyBodyError(int statusCode) {
        try {
            var constructor = errorType.getDeclaredConstructor();
            constructor.setAccessible(true);
            var instance = constructor.newInstance();
            setStatusIfPresent(instance, statusCode);
            return instance;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Request failed with HTTP " + statusCode + " and an empty body", e);
        }
    }

    @SuppressWarnings("java:S3011") // Reflection needed to set the status on an error built from a body-less response
    private void setStatusIfPresent(E instance, int statusCode) throws IllegalAccessException {
        try {
            var statusField = errorType.getDeclaredField("status");
            statusField.setAccessible(true);
            statusField.set(instance, statusCode);
        } catch (NoSuchFieldException | IllegalArgumentException e) {
            // error type has no usable status field
        }
    }

    private static void captureResponseMetadata(Object error, HttpResponse<String> httpResponse) {
        if (error instanceof ResponseMetadataAware aware) {
            var headers = httpResponse.headers();
            aware.captureResponseMetadata(httpResponse.statusCode(),
                    headers.firstValue(RETRY_AFTER).orElse(null),
                    headers.firstValue(CONTENT_TYPE).orElse(null));
        }
    }

    private boolean isSuccessStatusCode(HttpResponse<String> httpResponse) {
        return isSuccessStatusCode(httpResponse.statusCode());
    }

    private static boolean isSuccessStatusCode(int statusCode) {
        return HttpStatus.valueOf(statusCode).is2xxSuccessful();
    }

    private <T> Result<T, E> getResultOrFailure(HttpResponse<String> httpResponse, Class<T> responseType) {
        if (!isSuccessStatusCode(httpResponse)) {
            if (httpResponse.body() == null || httpResponse.body().isBlank()) {
                return Result.failure(createEmptyBodyError(httpResponse.statusCode()));
            }
            var error = readResponse(httpResponse, errorType);
            captureResponseMetadata(error, httpResponse);
            return Result.failure(error);
        }

        if (responseType == Void.class || httpResponse.statusCode() == HttpStatus.NO_CONTENT.value()) {
            return Result.success(null);
        }

        var response = readResponse(httpResponse, responseType);
        return Result.success(response);
    }
}

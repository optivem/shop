package com.mycompany.myshop.api.exception;

import com.mycompany.myshop.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.core.exceptions.ErpUnavailableException;
import com.mycompany.myshop.core.exceptions.NotExistValidationException;
import com.mycompany.myshop.core.exceptions.PaymentUnavailableException;
import com.mycompany.myshop.core.exceptions.ValidationException;
import com.mycompany.myshop.core.validation.TypeValidationMessageExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String GENERAL_ERROR_DETAIL = "An unexpected error occurred. Please try again later.";
    private static final String ERP_UNAVAILABLE_DETAIL = "Product information can't be retrieved right now";
    private static final String PAYMENT_UNAVAILABLE_DETAIL = "Payment is temporarily unavailable";
    private static final String SHIPPING_UNAVAILABLE_DETAIL = "Shipping is temporarily unavailable";
    private static final String TRACKING_UNAVAILABLE_DETAIL = "Tracking is temporarily unavailable";
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final Pattern CLASS_NAME_PATTERN = Pattern.compile(
            "(com\\.mycompany\\.myshop\\.core\\.dtos\\.[^\\[\\]\"\\s\\)]+)");

    private static final String VALIDATION_DETAIL = "The request contains one or more validation errors";
    private static final String VALIDATION_TITLE = "Validation Error";
    private static final String PROP_TIMESTAMP = "timestamp";
    private static final String PROP_ERRORS = "errors";
    private static final String PROP_FIELD = "field";
    private static final String PROP_MESSAGE = "message";

    @Value("${error.types.validation-error}")
    private String validationErrorTypeUri;

    @Value("${error.types.resource-not-found}")
    private String resourceNotFoundTypeUri;

    @Value("${error.types.bad-request}")
    private String badRequestTypeUri;

    @Value("${error.types.conflict}")
    private String conflictTypeUri;

    @Value("${error.types.internal-server-error}")
    private String internalServerErrorTypeUri;

    @Value("${error.types.service-unavailable}")
    private String serviceUnavailableTypeUri;

    // How long the ERP circuit breaker stays open; the 503 tells the client to retry after it.
    @Value("${resilience.circuit-breaker.wait-in-open-state:10s}")
    private Duration retryAfter;

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ProblemDetail> handleValidationException(ValidationException ex) {
        if (ex.getFieldName() != null) {
            ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    VALIDATION_DETAIL
            );
            problemDetail.setType(URI.create(validationErrorTypeUri));
            problemDetail.setTitle(VALIDATION_TITLE);
            problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

            List<Map<String, Object>> errors = new ArrayList<>();
            Map<String, Object> errorDetail = new HashMap<>();
            errorDetail.put(PROP_FIELD, ex.getFieldName());
            errorDetail.put(PROP_MESSAGE, ex.getMessage());
            errors.add(errorDetail);
            problemDetail.setProperty(PROP_ERRORS, errors);

            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(problemDetail);
        } else {
            ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    ex.getMessage()
            );
            problemDetail.setType(URI.create(validationErrorTypeUri));
            problemDetail.setTitle(VALIDATION_TITLE);
            problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(problemDetail);
        }
    }

    @ExceptionHandler(NotExistValidationException.class)
    public ResponseEntity<ProblemDetail> handleNotExistValidationException(NotExistValidationException ex) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                ex.getMessage()
        );
        problemDetail.setType(URI.create(resourceNotFoundTypeUri));
        problemDetail.setTitle("Resource Not Found");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problemDetail);
    }

    @ExceptionHandler(ErpUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleErpUnavailable(ErpUnavailableException ex) {
        // The ERP failure details (URL, status, body) are logged server-side only; the client is
        // told product information is temporarily unavailable.
        log.error("ERP unavailable", ex);

        var problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                ERP_UNAVAILABLE_DETAIL
        );
        problemDetail.setType(URI.create(serviceUnavailableTypeUri));
        problemDetail.setTitle("Service Unavailable");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, retryAfterSeconds())
                .body(problemDetail);
    }

    @ExceptionHandler(PaymentUnavailableException.class)
    public ResponseEntity<ProblemDetail> handlePaymentUnavailable(PaymentUnavailableException ex) {
        // The provider's failure details (URL, status, body) are logged server-side only; the client is
        // told payment is temporarily unavailable. No order was stored.
        log.error("Payment provider unavailable", ex);

        var problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                PAYMENT_UNAVAILABLE_DETAIL
        );
        problemDetail.setType(URI.create(serviceUnavailableTypeUri));
        problemDetail.setTitle("Service Unavailable");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, retryAfterSeconds())
                .body(problemDetail);
    }

    @ExceptionHandler(CarrierUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleCarrierUnavailable(CarrierUnavailableException ex) {
        // The carrier's failure details (URL, status, body) are logged server-side only; the client is told
        // which of the two is temporarily unavailable. The order was not changed.
        log.error("Carrier unavailable", ex);

        var problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                switch (ex.getOperation()) {
                    case SHIPPING -> SHIPPING_UNAVAILABLE_DETAIL;
                    case TRACKING -> TRACKING_UNAVAILABLE_DETAIL;
                }
        );
        problemDetail.setType(URI.create(serviceUnavailableTypeUri));
        problemDetail.setTitle("Service Unavailable");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, retryAfterSeconds())
                .body(problemDetail);
    }

    // Whole seconds, rounded up and never 0: Retry-After has no finer unit.
    private String retryAfterSeconds() {
        return String.valueOf(Math.max(1, (retryAfter.toMillis() + 999) / 1000));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "The resource was modified concurrently, please retry"
        );
        problemDetail.setType(URI.create(conflictTypeUri));
        problemDetail.setTitle("Conflict");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                   org.springframework.http.HttpHeaders headers,
                                                                   org.springframework.http.HttpStatusCode status,
                                                                   org.springframework.web.context.request.WebRequest request) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_CONTENT,
                VALIDATION_DETAIL
        );
        problemDetail.setType(URI.create(validationErrorTypeUri));
        problemDetail.setTitle(VALIDATION_TITLE);
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        List<Map<String, Object>> errors = new ArrayList<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            Map<String, Object> errorDetail = new HashMap<>();
            errorDetail.put(PROP_FIELD, ((FieldError) error).getField());
            errorDetail.put(PROP_MESSAGE, error.getDefaultMessage());
            errorDetail.put("code", error.getCode());
            errorDetail.put("rejectedValue", ((FieldError) error).getRejectedValue());
            errors.add(errorDetail);
        });
        problemDetail.setProperty(PROP_ERRORS, errors);

        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body((Object) problemDetail);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                   org.springframework.http.HttpHeaders headers,
                                                                   org.springframework.http.HttpStatusCode status,
                                                                   org.springframework.web.context.request.WebRequest request) {
        log.error("HttpMessageNotReadableException: {}", ex.getMessage(), ex);

        ProblemDetail problemDetail = tryParseFieldError(ex.getMessage());
        if (problemDetail != null) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body((Object) problemDetail);
        }

        if (ex.getCause() != null) {
            problemDetail = tryParseFieldError(ex.getCause().getMessage());
            if (problemDetail != null) {
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body((Object) problemDetail);
            }
        }

        problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Invalid request format"
        );
        problemDetail.setType(URI.create(badRequestTypeUri));
        problemDetail.setTitle("Bad Request");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body((Object) problemDetail);
    }

    private ProblemDetail tryParseFieldError(String message) {
        if (message == null) {
            return null;
        }

        Class<?> dtoClass = extractDtoClass(message);
        if (dtoClass == null) {
            return null;
        }

        Map<String, String> fieldErrorPatterns = TypeValidationMessageExtractor.extractFieldMessages(dtoClass);
        String lowerMessage = message.toLowerCase();

        return fieldErrorPatterns.entrySet().stream()
                .filter(entry -> lowerMessage.contains(entry.getKey().toLowerCase()))
                .findFirst()
                .map(entry -> {
                    String fieldName = entry.getKey();
                    String fieldMessage = entry.getValue();

                    ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                            HttpStatus.UNPROCESSABLE_CONTENT,
                            VALIDATION_DETAIL
                    );
                    pd.setType(URI.create(validationErrorTypeUri));
                    pd.setTitle(VALIDATION_TITLE);
                    pd.setProperty(PROP_TIMESTAMP, Instant.now());

                    List<Map<String, Object>> errors = new ArrayList<>();
                    Map<String, Object> errorDetail = new HashMap<>();
                    errorDetail.put(PROP_FIELD, fieldName);
                    errorDetail.put(PROP_MESSAGE, fieldMessage);
                    errorDetail.put("code", "TYPE_MISMATCH");
                    errors.add(errorDetail);
                    pd.setProperty(PROP_ERRORS, errors);

                    return pd;
                })
                .orElse(null);
    }

    private Class<?> extractDtoClass(String message) {
        Matcher matcher = CLASS_NAME_PATTERN.matcher(message);
        if (matcher.find()) {
            String className = matcher.group(1);
            try {
                return Class.forName(className);
            } catch (ClassNotFoundException e) {
                log.debug("Could not load class: {}", className);
            }
        }
        return null;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleGeneralException(Exception ex) {
        // The exception is logged server-side only. Its message (and its root cause's) can carry
        // internals such as SQL or connection details, so the client gets a generic detail instead.
        log.error("Unexpected error occurred", ex);

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                GENERAL_ERROR_DETAIL
        );
        problemDetail.setType(URI.create(internalServerErrorTypeUri));
        problemDetail.setTitle("Internal Server Error");
        problemDetail.setProperty(PROP_TIMESTAMP, Instant.now());

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problemDetail);
    }
}

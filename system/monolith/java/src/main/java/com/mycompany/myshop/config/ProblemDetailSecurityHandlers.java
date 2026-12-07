package com.mycompany.myshop.config;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** Writes 401 / 403 as RFC 7807 problem details, matching the shape of the API's other errors. */
@Component
public class ProblemDetailSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final TraceIdProblemDetailAdvice traceIds;

    public ProblemDetailSecurityHandlers(ObjectMapper objectMapper, @Value("${error.types.base-url}") String baseUrl,
            TraceIdProblemDetailAdvice traceIds) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.traceIds = traceIds;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        response.setHeader("WWW-Authenticate", "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication is required", "/unauthorized");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        // The CSRF filter denies before authorization runs, so an anonymous API call without a CSRF token lands here.
        // An anonymous caller has no session to forge: like Spring's ExceptionTranslationFilter, ask it to authenticate.
        if (isApi(request) && isAnonymous()) {
            commence(request, response, new InsufficientAuthenticationException(ex.getMessage(), ex));
            return;
        }
        write(response, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to perform this action",
            "/forbidden");
    }

    private boolean isAnonymous() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null || trustResolver.isAnonymous(authentication);
    }

    private static boolean isApi(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    private void write(HttpServletResponse response, HttpStatus status, String title, String detail, String typePath)
            throws IOException {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(baseUrl + typePath));
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        traceIds.stamp(problem);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}

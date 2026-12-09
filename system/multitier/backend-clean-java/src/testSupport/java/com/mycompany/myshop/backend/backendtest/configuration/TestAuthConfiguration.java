package com.mycompany.myshop.backend.backendtest.configuration;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Replaces the JWKS-backed decoder with one that accepts the opaque bearer tokens in {@link TestTokens},
 * so the real security filter chain (matchers, role mapping, error bodies) runs without an identity provider.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestAuthConfiguration {

    @Bean
    @Primary
    public JwtDecoder testJwtDecoder() {
        return token -> switch (token) {
            case TestTokens.ADMIN_TOKEN -> jwtWithRole(token, TestTokens.ADMIN_SUBJECT, "ADMIN");
            case TestTokens.CUSTOMER_TOKEN -> jwtWithRole(token, TestTokens.CUSTOMER_SUBJECT, "CUSTOMER");
            case TestTokens.OTHER_CUSTOMER_TOKEN -> jwtWithRole(token, TestTokens.OTHER_CUSTOMER_SUBJECT, "CUSTOMER");
            default -> throw new BadJwtException("Unknown test token");
        };
    }

    private static Jwt jwtWithRole(String token, String subject, String role) {
        var now = Instant.now();
        return Jwt.withTokenValue(token)
            .header("alg", "none")
            .subject(subject)
            .claim("preferred_username", subject)
            .claim("realm_access", Map.of("roles", List.of(role)))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(3600))
            .build();
    }
}

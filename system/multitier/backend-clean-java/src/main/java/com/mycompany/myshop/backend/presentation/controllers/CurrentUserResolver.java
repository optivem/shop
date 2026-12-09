package com.mycompany.myshop.backend.presentation.controllers;

import com.mycompany.myshop.backend.usecases.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

// Turns the verified bearer token into the caller the use cases understand. The ADMIN role comes from
// the authorities SecurityConfig mapped out of the token's realm roles.
final class CurrentUserResolver {

    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String USERNAME_CLAIM = "preferred_username";

    private CurrentUserResolver() {
    }

    static CurrentUser resolve(Authentication authentication, Jwt jwt) {
        var admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> ROLE_ADMIN.equals(authority.getAuthority()));
        return new CurrentUser(jwt.getSubject(), jwt.getClaimAsString(USERNAME_CLAIM), admin);
    }
}

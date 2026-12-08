package com.mycompany.myshop.controllers.web.storefront;

import com.mycompany.myshop.config.CurrentUserResolver;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Who the header shows as signed in, and which links they get (storefront-ux §3). */
public record StoreUser(String username, boolean admin, boolean canPlaceOrder, String givenName, String familyName) {

    /** The signed-in user, or null for an anonymous visitor. */
    public static StoreUser of(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        var user = CurrentUserResolver.resolve(authentication);
        var username = user.username() != null ? user.username() : authentication.getName();
        return new StoreUser(username, user.admin(), CurrentUserResolver.canPlaceOrder(authentication),
                user.givenName(), user.familyName());
    }

    /** The name the account nav shows: given + family name, else the username. */
    public String displayName() {
        var fullName = fullName();
        if (!fullName.isEmpty()) {
            return fullName;
        }
        return username == null ? "" : username.strip();
    }

    /** The account nav avatar's initials: of given + family name, else the username's first letter. */
    public String initials() {
        var initials = fullName().isEmpty()
                ? firstLetter(displayName())
                : firstLetter(givenName) + firstLetter(familyName);
        return initials.toUpperCase(Locale.ROOT);
    }

    private String fullName() {
        return Stream.of(givenName, familyName)
                .filter(part -> part != null && !part.isBlank())
                .map(String::strip)
                .collect(Collectors.joining(" "));
    }

    private static String firstLetter(String text) {
        return text == null || text.isBlank() ? "" : text.strip().substring(0, 1);
    }
}

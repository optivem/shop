package com.mycompany.myshop.controllers.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * `/sign-in?returnUrl=…` (storefront-ux §6.4): the header's "Sign in" link. The route requires a login, so an
 * anonymous visitor is sent to Keycloak and, once signed in, comes back here and on to {@code returnUrl}
 * (default `/`); a visitor who is already signed in goes straight there.
 */
@Controller
public class SignInController {

    @GetMapping("/sign-in")
    public String signIn(@RequestParam(required = false) String returnUrl) {
        return "redirect:" + safeReturnUrl(returnUrl);
    }

    /**
     * `/sign-up?returnUrl=…` (UC-013): the header's "Sign up" link. Like {@code /sign-in}, but the login it starts
     * opens Keycloak's registration form (SecurityConfig adds prompt=create), so a visitor creates a customer
     * account and comes back to {@code returnUrl} signed in.
     */
    @GetMapping("/sign-up")
    public String signUp(@RequestParam(required = false) String returnUrl) {
        return "redirect:" + safeReturnUrl(returnUrl);
    }

    /**
     * Only same-site relative paths are accepted as destinations (no open redirect). Control characters are
     * rejected too: browsers strip tab, CR and LF from a URL, so {@code /\t/evil.com} would be followed as
     * {@code //evil.com}.
     */
    static String safeReturnUrl(String value) {
        var sameSite = value != null && value.startsWith("/") && !value.startsWith("//") && !value.startsWith("/\\")
                && value.chars().noneMatch(c -> c < 0x20 || c == 0x7f);
        return sameSite ? value : "/";
    }
}

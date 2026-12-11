package com.mycompany.myshop.testkit.driver.adapter.shared.client.playwright;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.TestUser;

import java.nio.file.Files;
import java.nio.file.Path;

public class KeycloakUiLogin {
    private static final String USERNAME_SELECTOR = "#username";
    private static final String PASSWORD_SELECTOR = "#password";
    private static final String SUBMIT_SELECTOR = "#kc-login";
    private static final String REGISTER_FORM_SELECTOR = "#kc-register-form";
    private static final String REGISTER_SUBMIT_SELECTOR = "#kc-register-form [type='submit']";
    /** The field errors Keycloak shows on a rejected registration (e.g. a username that is taken). */
    private static final String REGISTER_ERROR_SELECTOR = "#kc-register-form .kc-feedback-text";
    private static final String PASSWORD_CONFIRM_SELECTOR = "#password-confirm";
    private static final String EMAIL_SELECTOR = "#email";
    private static final String FIRST_NAME_SELECTOR = "#firstName";
    private static final String LAST_NAME_SELECTOR = "#lastName";
    private static final String COUNTRY_SELECTOR = "#country";
    /** The storefront's header link for anonymous visitors; apps that force login on every page never show it. */
    private static final String SIGN_IN_SELECTOR = "[data-testid='sign-in']";
    /**
     * The alert the app shows when the OIDC code exchange fails (the code stays in the URL, the app never shows).
     * Only this alert: a page's own alert (e.g. the catalog's "Products are temporarily unavailable.") is not a
     * failed sign-in, so the wait goes on for the app.
     */
    private static final String SIGN_IN_ERROR_SELECTOR = "[data-testid='sign-in-error']";
    private static final int TIMEOUT_MILLISECONDS = 30_000;

    private final String keycloakBaseUrl;
    private final TestUser user;

    private KeycloakUiLogin(String keycloakBaseUrl, TestUser user) {
        this.keycloakBaseUrl = keycloakBaseUrl;
        this.user = user;
    }

    public static KeycloakUiLogin forBaseUrl(String keycloakBaseUrl) {
        return forBaseUrl(keycloakBaseUrl, TestUser.CUSTOMER);
    }

    public static KeycloakUiLogin forBaseUrl(String keycloakBaseUrl, TestUser user) {
        if (keycloakBaseUrl == null || keycloakBaseUrl.isBlank()) {
            return null;
        }
        return new KeycloakUiLogin(keycloakBaseUrl, user);
    }

    public TestUser getUser() {
        return user;
    }

    public boolean isLoginPage(Page page) {
        return page.url().startsWith(keycloakBaseUrl);
    }

    /** Logs in if the page is on the Keycloak login form; returns true when a login was performed. */
    public boolean loginIfRequired(Page page) {
        if (!isLoginPage(page)) {
            return false;
        }
        login(page);
        return true;
    }

    /**
     * Waits until the Keycloak login form, the app-ready selector or the "Sign In" link shows, and logs in if needed.
     * An app with an anonymous storefront shows "Sign In" instead of redirecting, so it is clicked to reach the login.
     */
    public void ensureLoggedIn(Page page, String appReadySelector) {
        page.waitForSelector(SUBMIT_SELECTOR + ", " + appReadySelector + ", " + SIGN_IN_SELECTOR,
                new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        if (!isLoginPage(page) && !page.isVisible(appReadySelector) && page.isVisible(SIGN_IN_SELECTOR)) {
            page.click(SIGN_IN_SELECTOR);
            // Keycloak shows its form, or sends the browser straight back when it already has a session.
            page.waitForSelector(SUBMIT_SELECTOR + ", " + appReadySelector,
                    new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        }
        if (isLoginPage(page)) {
            login(page);
            awaitAppReady(page, appReadySelector);
        }
    }

    /**
     * Waits for the app after a login. When the app does not show (a blank or intermediate page after the redirect
     * back), the sign-in is retried once: the login form again if the browser is still on Keycloak, else a reload.
     * If the app still does not show, fails with the page URL and a screenshot file.
     */
    private void awaitAppReady(Page page, String appReadySelector) {
        try {
            waitForApp(page, appReadySelector);
            return;
        } catch (PlaywrightException firstFailure) {
            System.err.println("Sign-in did not return to the app at " + page.url() + "; retrying once");
        }
        if (isLoginPage(page)) {
            login(page);
        } else {
            page.reload();
        }
        try {
            waitForApp(page, appReadySelector);
        } catch (PlaywrightException retryFailure) {
            throw new IllegalStateException("Sign-in did not return to the app (waiting for '" + appReadySelector
                    + "'). Page URL: " + page.url() + ". Screenshot: " + saveScreenshot(page), retryFailure);
        }
    }

    /** Waits for the app; fails at once with the alert's text when the app shows a sign-in error instead. */
    private void waitForApp(Page page, String appReadySelector) {
        page.waitForSelector(appReadySelector + ", " + SIGN_IN_ERROR_SELECTOR,
                new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        if (!page.isVisible(appReadySelector)) {
            String alertText = page.locator(SIGN_IN_ERROR_SELECTOR).first().innerText().trim();
            throw new SignInFailedException("Sign-in failed: the app showed an error alert: '" + alertText
                    + "'. Page URL: " + page.url());
        }
    }

    private static final class SignInFailedException extends RuntimeException {
        SignInFailedException(String message) {
            super(message);
        }
    }

    private static String saveScreenshot(Page page) {
        try {
            Path path = Path.of("build", "keycloak-login-failure-" + System.currentTimeMillis() + ".png").toAbsolutePath();
            Files.createDirectories(path.getParent());
            page.screenshot(new Page.ScreenshotOptions().setPath(path));
            return path.toString();
        } catch (Exception e) {
            return "not saved (" + e.getMessage() + ")";
        }
    }

    /**
     * Fills in and submits Keycloak's registration form (UC-013) for this login's user, then waits until the app
     * shows {@code appReadySelector}.
     *
     * @return null when the app was reached, else the errors the registration form showed
     */
    public String register(Page page, String email, String firstName, String lastName, String country,
                           String appReadySelector) {
        page.waitForSelector(REGISTER_FORM_SELECTOR, new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        page.fill(USERNAME_SELECTOR, user.getUsername());
        page.fill(PASSWORD_SELECTOR, user.getPassword());
        page.fill(PASSWORD_CONFIRM_SELECTOR, user.getPassword());
        page.fill(EMAIL_SELECTOR, email);
        page.fill(FIRST_NAME_SELECTOR, firstName);
        page.fill(LAST_NAME_SELECTOR, lastName);
        page.selectOption(COUNTRY_SELECTOR, country);
        page.click(REGISTER_SUBMIT_SELECTOR);
        page.waitForSelector(appReadySelector + ", " + REGISTER_ERROR_SELECTOR,
                new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        if (isLoginPage(page)) {
            return String.join("; ", page.locator(REGISTER_ERROR_SELECTOR).allInnerTexts());
        }
        return null;
    }

    /** Waits for the login form, without filling it in. */
    public void waitForLoginForm(Page page) {
        page.waitForSelector(SUBMIT_SELECTOR, new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
    }

    private void login(Page page) {
        page.waitForSelector(SUBMIT_SELECTOR, new Page.WaitForSelectorOptions().setTimeout(TIMEOUT_MILLISECONDS));
        page.fill(USERNAME_SELECTOR, user.getUsername());
        page.fill(PASSWORD_SELECTOR, user.getPassword());
        page.click(SUBMIT_SELECTOR);
        page.waitForURL(url -> !url.startsWith(keycloakBaseUrl),
                new Page.WaitForURLOptions().setTimeout(TIMEOUT_MILLISECONDS));
    }
}

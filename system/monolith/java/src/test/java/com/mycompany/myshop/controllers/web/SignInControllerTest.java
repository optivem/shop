package com.mycompany.myshop.controllers.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SignInControllerTest {

    @ParameterizedTest
    @ValueSource(strings = {"/cart", "/?category=Laptops&q=a"})
    void keepsSameSiteRelativePaths(String returnUrl) {
        assertThat(SignInController.safeReturnUrl(returnUrl)).isEqualTo(returnUrl);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "https://evil.example", "//evil.example", "/\\evil.example", "/\t/evil.example",
            "/\r/evil.example", "/\n/evil.example"})
    void fallsBackToTheHomePageForAnythingElse(String returnUrl) {
        assertThat(SignInController.safeReturnUrl(returnUrl)).isEqualTo("/");
    }
}

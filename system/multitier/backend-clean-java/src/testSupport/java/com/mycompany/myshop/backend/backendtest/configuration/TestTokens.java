package com.mycompany.myshop.backend.backendtest.configuration;

/**
 * The opaque bearer tokens the tests send, and the token subject each one stands for. Kept apart from
 * the decoder that accepts them, so a test can name a caller without depending on the security setup.
 */
public final class TestTokens {

    public static final String ADMIN_TOKEN = "admin-token";
    public static final String CUSTOMER_TOKEN = "customer-token";
    public static final String OTHER_CUSTOMER_TOKEN = "other-customer-token";

    public static final String ADMIN_SUBJECT = "admin-user";
    public static final String CUSTOMER_SUBJECT = "customer-user";
    public static final String OTHER_CUSTOMER_SUBJECT = "other-customer-user";

    private TestTokens() {
    }
}

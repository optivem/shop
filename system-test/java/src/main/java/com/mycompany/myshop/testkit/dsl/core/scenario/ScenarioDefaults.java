package com.mycompany.myshop.testkit.dsl.core.scenario;

import com.mycompany.myshop.testkit.common.domain.OrderStatus;

/**
 * Default values for Gherkin test steps.
 * These defaults are used when test data is not explicitly specified.
 */
public final class ScenarioDefaults {

    // Product defaults
    public static final String DEFAULT_SKU = "DEFAULT-SKU";
    public static final String DEFAULT_UNIT_PRICE = "20.00";

    // Order defaults
    public static final String DEFAULT_ORDER_NUMBER = "DEFAULT-ORDER";
    public static final String DEFAULT_QUANTITY = "1";
    public static final String DEFAULT_TRACKING_NUMBER = "DEFAULT-TRACKING";
    public static final String DEFAULT_COUNTRY = "US";
    public static final OrderStatus DEFAULT_ORDER_STATUS = OrderStatus.PLACED;

    // Shipping address / profile defaults (the shipping address country defaults to DEFAULT_COUNTRY)
    public static final String DEFAULT_FIRST_NAME = "Ana";
    public static final String DEFAULT_LAST_NAME = "Novak";
    public static final String DEFAULT_STREET = "Main St 1";
    public static final String DEFAULT_POSTAL_CODE = "10115";
    public static final String DEFAULT_CITY = "Berlin";
    public static final String DEFAULT_PROFILE_COUNTRY = "DE";
    /** The shipping country a visitor chooses when signing up (UC-013). */
    public static final String DEFAULT_SIGN_UP_COUNTRY = "GB";

    // Promotion defaults
    public static final boolean DEFAULT_PROMOTION_ACTIVE = false;
    public static final String DEFAULT_PROMOTION_DISCOUNT = "1.00";

    // Tax defaults
    public static final String DEFAULT_TAX_RATE = "0.07";

    // Coupon defaults
    public static final String DEFAULT_COUPON_CODE = "DEFAULT-COUPON";
    public static final String DEFAULT_DISCOUNT_RATE = "0.10";
    public static final String DEFAULT_VALID_FROM = "2024-01-01T00:00:00Z";
    public static final String DEFAULT_VALID_TO = "2024-12-31T23:59:59Z";
    public static final String DEFAULT_USAGE_LIMIT = "1000";

    // Clock defaults
    /** The time the clock gives a scenario that doesn't set it (a given clock without a time is DEFAULT_TIME). */
    public static final String DEFAULT_NOW = "2024-01-15T10:30:00Z";
    public static final String DEFAULT_TIME = "2025-12-24T10:00:00Z";
    public static final String WEEKDAY_TIME = "2026-01-15T10:30:00Z";
    public static final String WEEKEND_TIME = "2026-01-17T10:30:00Z";

    /** Leaves the field out of the request: null is omitted from the JSON. */
    public static final String EMPTY = null;

    /** Sends the field as an empty string ("") on the wire, so a typed field can be shown to reject it. */
    public static final String EMPTY_STRING = "";

    private ScenarioDefaults() {
        // Prevent instantiation
    }
}

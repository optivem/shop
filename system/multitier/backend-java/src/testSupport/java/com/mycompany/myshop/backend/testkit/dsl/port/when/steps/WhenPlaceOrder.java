package com.mycompany.myshop.backend.testkit.dsl.port.when.steps;

import com.mycompany.myshop.backend.testkit.dsl.port.when.steps.base.WhenStep;

public interface WhenPlaceOrder extends WhenStep {
    WhenPlaceOrder withSku(String sku);

    /**
     * The quantity as text, the way the system test passes it — {@code "5"}, but also a value that is
     * not an integer: {@code "3.5"}, {@code "lala"}, {@code ""}, or {@code null}. That lets a rejection
     * scenario read the same as it does in the system test.
     */
    WhenPlaceOrder withQuantity(String quantity);

    WhenPlaceOrder withCountry(String country);

    WhenPlaceOrder withCouponCode(String couponCode);

    /** Uses the default coupon code — the one {@code given().coupon()} publishes when left unstated. */
    WhenPlaceOrder withCouponCode();
}

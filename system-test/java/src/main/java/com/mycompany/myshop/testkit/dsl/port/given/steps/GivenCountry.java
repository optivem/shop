package com.mycompany.myshop.testkit.dsl.port.given.steps;

import com.mycompany.myshop.testkit.dsl.port.given.steps.base.GivenStep;

public interface GivenCountry extends GivenStep {
    GivenCountry withCode(String country);

    /**
     * A country code the system offers as it is (checkout's and the profile's US, DE or GB), staged without an
     * alias. Every scenario that stages the same code shares its stub, so only one test at a time may use it.
     */
    GivenCountry withLiteralCode(String country);

    GivenCountry withTaxRate(String taxRate);
}

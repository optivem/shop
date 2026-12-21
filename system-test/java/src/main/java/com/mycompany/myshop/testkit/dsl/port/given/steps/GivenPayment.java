package com.mycompany.myshop.testkit.dsl.port.given.steps;

import com.mycompany.myshop.testkit.dsl.port.given.steps.base.GivenStep;

public interface GivenPayment extends GivenStep {
    /** The Payment provider approves the payment, with this payment reference. */
    GivenPayment approves(String paymentReference);

    /** The Payment provider declines the payment. */
    GivenPayment declines();

    /** The Payment provider can't be reached. */
    GivenPayment unavailable();
}

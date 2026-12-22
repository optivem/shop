package com.mycompany.myshop.testkit.dsl.port.when.steps;

import com.mycompany.myshop.testkit.dsl.port.when.steps.base.WhenStep;

public interface WhenShipOrder extends WhenStep {
    WhenShipOrder withOrderNumber(String orderNumber);

    /** The carrier is unavailable when the admin ships the order. */
    WhenShipOrder withCarrierUnavailable();
}

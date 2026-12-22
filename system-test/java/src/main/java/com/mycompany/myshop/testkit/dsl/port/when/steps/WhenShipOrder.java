package com.mycompany.myshop.testkit.dsl.port.when.steps;

import com.mycompany.myshop.testkit.dsl.port.when.steps.base.WhenStep;

public interface WhenShipOrder extends WhenStep {
    WhenShipOrder withOrderNumber(String orderNumber);
}

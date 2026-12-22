package com.mycompany.myshop.testkit.dsl.port.when.steps;

import com.mycompany.myshop.testkit.dsl.port.when.steps.base.WhenStep;

public interface WhenCarrierReportsDelivery extends WhenStep {
    WhenCarrierReportsDelivery withOrderNumber(String orderNumber);
}

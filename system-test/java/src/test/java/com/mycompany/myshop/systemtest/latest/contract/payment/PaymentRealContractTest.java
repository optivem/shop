package com.mycompany.myshop.systemtest.latest.contract.payment;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;

public class PaymentRealContractTest extends BasePaymentContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.REAL;
    }
}

package com.mycompany.myshop.systemtest.latest.contract.payment;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.optivem.testing.Isolated;

// Isolated: the stub's one payments endpoint answers one outcome at a time, so no other test may stage it meanwhile.
@Isolated
class PaymentStubContractIsolatedTest extends BasePaymentContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }
}

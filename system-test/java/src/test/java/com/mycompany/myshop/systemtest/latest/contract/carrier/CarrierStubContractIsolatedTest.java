package com.mycompany.myshop.systemtest.latest.contract.carrier;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.optivem.testing.Isolated;

// Isolated: the stub's one create-shipment endpoint answers one tracking number at a time, so no other test may stage it meanwhile.
@Isolated
class CarrierStubContractIsolatedTest extends BaseCarrierContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }
}

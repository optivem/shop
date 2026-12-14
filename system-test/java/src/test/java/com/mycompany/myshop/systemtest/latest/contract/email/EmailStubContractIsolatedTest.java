package com.mycompany.myshop.systemtest.latest.contract.email;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.optivem.testing.Isolated;

// Isolated: the stub's one emails endpoint answers one outcome at a time, so no other test may stage it meanwhile.
@Isolated
class EmailStubContractIsolatedTest extends BaseEmailContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }
}

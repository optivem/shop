package com.mycompany.myshop.systemtest.latest.contract.carrier;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;

public class CarrierRealContractTest extends BaseCarrierContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.REAL;
    }
}

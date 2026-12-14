package com.mycompany.myshop.systemtest.latest.contract.email;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;

public class EmailRealContractTest extends BaseEmailContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.REAL;
    }
}

package com.mycompany.myshop.systemtest.latest.contract.erp;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.optivem.testing.Isolated;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ErpStubContractTest extends BaseErpContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }

    @Test
    @Isolated("takes the shared ERP stub down; parallel runs would clash on the ERP")
    void shouldBeUnavailableWhenConfiguredUnavailable() {
        assertDoesNotThrow(() -> scenario
                .given().products().withProduct("BOOK-123", "12.00")
                .and().erp().unavailable()
                .then().erp().isUnavailable());
    }
}

package com.mycompany.myshop.systemtest.latest.contract.erp;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import com.mycompany.myshop.systemtest.latest.contract.base.BaseExternalSystemContractTest;
import com.optivem.testing.Isolated;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@Isolated
class ErpStubContractIsolatedTest extends BaseExternalSystemContractTest {
    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }

    @Test
    void shouldBeUnavailableWhenConfiguredUnavailable() {
        assertDoesNotThrow(() -> scenario
                .given().products().withProduct("BOOK-123", "12.00")
                .and().erp().unavailable()
                .then().erp().isUnavailable());
    }
}

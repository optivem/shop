package com.mycompany.myshop.systemtest.latest.contract.tax;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class TaxStubContractTest extends BaseTaxContractTest {
    // The shared test has an empty Given; the stub has no tax rates of its own, so stand in for the real US rate.
    @BeforeEach
    void stubTheUsTaxRate() {
        scenario.given().country().withCode("US").withTaxRate("0.09").then();
    }

    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }

    @Test
    void shouldBeAbleToGetConfiguredTaxRate() {
        assertDoesNotThrow(() -> scenario
                .given().country().withCode("LALA").withTaxRate("0.23")
                .then().country("LALA").hasCountry("LALA").hasTaxRate("0.23"));
    }
}

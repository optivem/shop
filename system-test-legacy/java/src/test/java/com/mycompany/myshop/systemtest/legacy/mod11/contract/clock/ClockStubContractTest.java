package com.mycompany.myshop.systemtest.legacy.mod11.contract.clock;

import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import org.junit.jupiter.api.BeforeEach;

class ClockStubContractTest extends BaseClockContractTest {
    // The shared test has an empty Given; the stub has no time of its own, so stand in for the real clock's.
    @BeforeEach
    void stubTheTime() {
        scenario.given().clock().then();
    }

    @Override
    protected ExternalSystemMode getFixedExternalSystemMode() {
        return ExternalSystemMode.STUB;
    }
}

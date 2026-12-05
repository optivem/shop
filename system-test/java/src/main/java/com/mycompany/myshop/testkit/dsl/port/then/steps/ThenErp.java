package com.mycompany.myshop.testkit.dsl.port.then.steps;

public interface ThenErp {
    /** Every ERP call fails: asking the ERP for its product list gets an error instead of the products. */
    ThenErp isUnavailable();

    ThenErp and();
}

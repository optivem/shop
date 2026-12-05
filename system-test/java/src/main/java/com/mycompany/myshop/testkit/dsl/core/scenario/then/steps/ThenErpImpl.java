package com.mycompany.myshop.testkit.dsl.core.scenario.then.steps;

import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.port.then.steps.ThenErp;

public class ThenErpImpl implements ThenErp {
    private final UseCaseDsl app;

    public ThenErpImpl(UseCaseDsl app) {
        this.app = app;
    }

    @Override
    public ThenErpImpl isUnavailable() {
        app.erp().getProducts().execute().shouldFail();
        return this;
    }

    @Override
    public ThenErpImpl and() {
        return this;
    }
}

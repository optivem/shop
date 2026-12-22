package com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.base;

import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.BaseUseCase;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;

public abstract class BaseCarrierUseCase<R, V> extends BaseUseCase<CarrierDriver, R, V> {
    protected BaseCarrierUseCase(CarrierDriver driver, UseCaseContext context) {
        super(driver, context);
    }
}

package com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases;

import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseResult;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.base.BaseCarrierUseCase;

/** The carrier gives this order's shipment a tracking number of the scenario's own; the real carrier numbers it itself. */
public class ReturnsUnavailable extends BaseCarrierUseCase<Void, VoidVerification> {
    public ReturnsUnavailable(CarrierDriver driver, UseCaseContext context) {
        super(driver, context);
    }

    @Override
    public UseCaseResult<Void, VoidVerification> execute() {
        var result = driver.returnsUnavailable();

        return new UseCaseResult<>(result.mapError(e -> SystemError.of(e.getMessage())), context, VoidVerification::new);
    }
}

package com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases;

import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseResult;
import com.mycompany.myshop.testkit.dsl.core.shared.VoidVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.base.BaseCarrierUseCase;

/** The carrier reports the shipment with this tracking number (the real one, not an alias) as delivered. */
public class ReportsDelivered extends BaseCarrierUseCase<Void, VoidVerification> {
    private String trackingNumber;

    public ReportsDelivered(CarrierDriver driver, UseCaseContext context) {
        super(driver, context);
    }

    public ReportsDelivered trackingNumber(String trackingNumber) {
        this.trackingNumber = trackingNumber;
        return this;
    }

    @Override
    public UseCaseResult<Void, VoidVerification> execute() {
        var result = driver.returnsShipmentStatus(trackingNumber, "DELIVERED");

        return new UseCaseResult<>(result.mapError(e -> SystemError.of(e.getMessage())), context, VoidVerification::new);
    }
}

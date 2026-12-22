package com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases;

import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.ShipmentResponse;
import com.mycompany.myshop.testkit.dsl.core.shared.ResponseVerification;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseResult;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.base.BaseCarrierUseCase;

/** The shipment with this tracking number (the real one, not an alias), as the carrier reports it now. */
public class GetShipment extends BaseCarrierUseCase<ShipmentResponse, ResponseVerification<ShipmentResponse>> {
    private String trackingNumber;

    public GetShipment(CarrierDriver driver, UseCaseContext context) {
        super(driver, context);
    }

    public GetShipment trackingNumber(String trackingNumber) {
        this.trackingNumber = trackingNumber;
        return this;
    }

    @Override
    public UseCaseResult<ShipmentResponse, ResponseVerification<ShipmentResponse>> execute() {
        var result = driver.getShipment(trackingNumber);

        return new UseCaseResult<>(result.mapError(e -> SystemError.of(e.getMessage())), context, ResponseVerification::new);
    }
}

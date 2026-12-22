package com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier;

import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.GetShipment;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.ReportsDelivered;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.ReturnsShipmentCreated;
import com.mycompany.myshop.testkit.dsl.core.usecase.external.carrier.usecases.ReturnsUnavailable;

public class CarrierDsl implements AutoCloseable {
    protected final CarrierDriver driver;
    protected final UseCaseContext context;

    public CarrierDsl(CarrierDriver driver, UseCaseContext context) {
        this.driver = driver;
        this.context = context;
    }

    @Override
    public void close() {
        Closer.close(driver);
    }

    public ReturnsShipmentCreated returnsShipmentCreated() {
        return new ReturnsShipmentCreated(driver, context);
    }

    public ReturnsUnavailable returnsUnavailable() {
        return new ReturnsUnavailable(driver, context);
    }

    public ReportsDelivered reportsDelivered() {
        return new ReportsDelivered(driver, context);
    }

    public GetShipment getShipment() {
        return new GetShipment(driver, context);
    }
}

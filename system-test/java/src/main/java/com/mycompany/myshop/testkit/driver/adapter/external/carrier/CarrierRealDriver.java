package com.mycompany.myshop.testkit.driver.adapter.external.carrier;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.CarrierRealClient;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error.CarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class CarrierRealDriver extends BaseCarrierDriver<CarrierRealClient> {
    private static final String DELIVERED = "DELIVERED";

    public CarrierRealDriver(String baseUrl) {
        super(new CarrierRealClient(baseUrl));
    }

    // The simulator numbers its own shipments, so there is nothing to stage.
    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentCreated(String trackingNumber) {
        return Result.success();
    }

    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentCreatedFor(String orderNumber, String trackingNumber) {
        return Result.success();
    }

    // The simulator can't be made unavailable, so there is nothing to stage.
    @Override
    public Result<Void, CarrierErrorResponse> returnsUnavailable() {
        return Result.success();
    }

    // A new shipment is IN_TRANSIT; only a delivery has to be reported to the simulator.
    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentStatus(String trackingNumber, String status) {
        if (!DELIVERED.equals(status)) {
            return Result.success();
        }
        return client.markDelivered(trackingNumber)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }
}

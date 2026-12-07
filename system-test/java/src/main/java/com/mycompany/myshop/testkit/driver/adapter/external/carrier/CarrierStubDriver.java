package com.mycompany.myshop.testkit.driver.adapter.external.carrier;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.CarrierStubClient;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtShipmentResponse;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error.CarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class CarrierStubDriver extends BaseCarrierDriver<CarrierStubClient> {
    private static final String IN_TRANSIT = "IN_TRANSIT";

    public CarrierStubDriver(String baseUrl) {
        super(new CarrierStubClient(baseUrl));
    }

    @Override
    public void close() {
        client.removeStubs();
        super.close();
    }

    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentCreated(String trackingNumber) {
        var response = ExtShipmentResponse.builder().trackingNumber(trackingNumber).status(IN_TRANSIT).build();
        return client.configureCreateShipment(response)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentStatus(String trackingNumber, String status) {
        var response = ExtShipmentResponse.builder().trackingNumber(trackingNumber).status(status).build();
        return client.configureGetShipment(response)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }
}

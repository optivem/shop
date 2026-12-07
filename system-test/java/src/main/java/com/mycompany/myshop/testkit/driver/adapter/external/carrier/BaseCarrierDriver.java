package com.mycompany.myshop.testkit.driver.adapter.external.carrier;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.BaseCarrierClient;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtCreateShipmentRequest;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtShipmentResponse;
import com.mycompany.myshop.testkit.driver.port.external.carrier.CarrierDriver;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.CreateShipmentRequest;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.ShipmentResponse;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error.CarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BaseCarrierDriver<C extends BaseCarrierClient> implements CarrierDriver {
    protected final C client;

    protected BaseCarrierDriver(C client) {
        this.client = client;
    }

    @Override
    public void close() {
        Closer.close(client);
    }

    @Override
    public Result<Void, CarrierErrorResponse> goToCarrier() {
        return client.checkHealth()
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<ShipmentResponse, CarrierErrorResponse> createShipment(CreateShipmentRequest request) {
        var extRequest = ExtCreateShipmentRequest.builder().orderNumber(request.getOrderNumber()).build();
        return client.createShipment(extRequest)
                .map(BaseCarrierDriver::toShipment)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<ShipmentResponse, CarrierErrorResponse> getShipment(String trackingNumber) {
        return client.getShipment(trackingNumber)
                .map(BaseCarrierDriver::toShipment)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }

    private static ShipmentResponse toShipment(ExtShipmentResponse ext) {
        return ShipmentResponse.builder()
                .trackingNumber(ext.getTrackingNumber())
                .orderNumber(ext.getOrderNumber())
                .status(ext.getStatus())
                .build();
    }
}

package com.mycompany.myshop.testkit.driver.adapter.external.carrier;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.CarrierStubClient;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtShipmentResponse;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error.CarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

import java.util.HashMap;
import java.util.Map;

public class CarrierStubDriver extends BaseCarrierDriver<CarrierStubClient> {
    private static final String IN_TRANSIT = "IN_TRANSIT";

    /** The order of each shipment staged for one, by tracking number, so a later status still names its order. */
    private final Map<String, String> orderNumbers = new HashMap<>();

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
    public Result<Void, CarrierErrorResponse> returnsShipmentCreatedFor(String orderNumber, String trackingNumber) {
        orderNumbers.put(trackingNumber, orderNumber);
        var response = ExtShipmentResponse.builder()
                .trackingNumber(trackingNumber)
                .orderNumber(orderNumber)
                .status(IN_TRANSIT)
                .build();
        var created = client.configureCreateShipmentFor(orderNumber, response)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
        return created.isFailure() ? created : returnsShipmentStatus(trackingNumber, IN_TRANSIT);
    }

    @Override
    public Result<Void, CarrierErrorResponse> returnsUnavailable() {
        return client.configureCreateShipmentUnavailable()
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<Void, CarrierErrorResponse> returnsShipmentStatus(String trackingNumber, String status) {
        var response = ExtShipmentResponse.builder()
                .trackingNumber(trackingNumber)
                .orderNumber(orderNumbers.get(trackingNumber))
                .status(status)
                .build();
        return client.configureGetShipment(response)
                .mapError(ext -> new CarrierErrorResponse(ext.getMessage()));
    }
}

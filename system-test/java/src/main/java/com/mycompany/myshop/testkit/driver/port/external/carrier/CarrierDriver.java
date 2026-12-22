package com.mycompany.myshop.testkit.driver.port.external.carrier;

import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.CreateShipmentRequest;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.ShipmentResponse;
import com.mycompany.myshop.testkit.driver.port.external.carrier.dtos.error.CarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public interface CarrierDriver extends AutoCloseable {
    Result<Void, CarrierErrorResponse> goToCarrier();

    Result<ShipmentResponse, CarrierErrorResponse> createShipment(CreateShipmentRequest request);

    Result<ShipmentResponse, CarrierErrorResponse> getShipment(String trackingNumber);

    /** The next shipment created gets this tracking number. The real carrier numbers its own shipments, so it does nothing there. */
    Result<Void, CarrierErrorResponse> returnsShipmentCreated(String trackingNumber);

    /**
     * The shipment created for this order gets this tracking number and is IN_TRANSIT; other orders' shipments are not
     * affected. The real carrier numbers its own shipments, so it does nothing there.
     */
    Result<Void, CarrierErrorResponse> returnsShipmentCreatedFor(String orderNumber, String trackingNumber);

    /** Creating a shipment fails as the carrier being unavailable. The real carrier can't be made unavailable, so it does nothing there. */
    Result<Void, CarrierErrorResponse> returnsUnavailable();

    /** The shipment is reported with this status (IN_TRANSIT or DELIVERED). The real carrier starts IN_TRANSIT and is told when it is delivered. */
    Result<Void, CarrierErrorResponse> returnsShipmentStatus(String trackingNumber, String status);
}

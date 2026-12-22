package com.mycompany.myshop.backend.domain.gateways;

import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;

public interface CarrierGateway {

    // Asks the carrier to ship the order; answers with the new shipment's tracking number, never blank.
    String createShipment(OrderNumber orderNumber);

    // Cancels the shipment at the carrier; cancelling a cancelled one is not an error.
    void cancelShipment(String trackingNumber);

    // Where the shipment is now, as the carrier reports it.
    ShipmentStatus getShipmentStatus(String trackingNumber);
}

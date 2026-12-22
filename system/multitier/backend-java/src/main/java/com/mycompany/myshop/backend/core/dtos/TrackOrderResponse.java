package com.mycompany.myshop.backend.core.dtos;

import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Where an order's shipment is: the carrier's tracking number and the shipment status. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TrackOrderResponse {
    private String trackingNumber;
    private CarrierShipmentStatus status;
}

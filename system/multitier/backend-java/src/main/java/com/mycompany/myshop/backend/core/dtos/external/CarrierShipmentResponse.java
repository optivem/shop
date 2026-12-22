package com.mycompany.myshop.backend.core.dtos.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/** The carrier's answer about one shipment: its tracking number and where it is now. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CarrierShipmentResponse {
    private String trackingNumber;
    private String orderNumber;
    private CarrierShipmentStatus status;
}

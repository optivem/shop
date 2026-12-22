package com.mycompany.myshop.backend.infrastructure.external.carrier;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;
import lombok.Data;

// ignoreUnknown because the carrier owns this shape and can add to it without telling us.
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class CarrierShipmentResponse {
    private String trackingNumber;
    private String orderNumber;
    private ShipmentStatus status;
}

package com.mycompany.myshop.backend.infrastructure.external.carrier;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
class CarrierShipmentRequest {
    private String orderNumber;
}

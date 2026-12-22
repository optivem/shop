package com.mycompany.myshop.backend.core.dtos.external;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What the carrier is asked to ship: the order, by its number. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CarrierShipmentRequest {
    private String orderNumber;
}

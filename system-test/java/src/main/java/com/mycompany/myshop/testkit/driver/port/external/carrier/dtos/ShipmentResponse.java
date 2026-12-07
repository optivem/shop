package com.mycompany.myshop.testkit.driver.port.external.carrier.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentResponse {
    private String trackingNumber;
    private String orderNumber;
    /** IN_TRANSIT or DELIVERED. */
    private String status;
}

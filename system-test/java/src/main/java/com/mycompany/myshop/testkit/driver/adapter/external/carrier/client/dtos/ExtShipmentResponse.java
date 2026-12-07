package com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtShipmentResponse {
    private String trackingNumber;
    private String orderNumber;
    private String status;
}

package com.mycompany.myshop.testkit.driver.port.external.erp.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GetProductResponse {
    private String sku;
    private BigDecimal price;
    private String title;
    private String description;
    private String category;
    private String brand;
    private String imageUrl;
    /** Stock the ERP reports; read-only, so a scenario cannot set it. */
    private Integer availableQuantity;
}

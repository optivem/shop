package com.mycompany.myshop.testkit.driver.port.external.erp.dtos;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ReturnsProductRequest {
    private String sku;
    private String price;
    private String title;
    private String description;
    private String category;
    private String brand;
    private String imageUrl;
    /** Weight in kilograms the ERP reports; null leaves it unreported, so no formula term is derived from it. */
    private String weight;
    /** Units the ERP reports in stock; null leaves the driver's default. */
    private Integer availableQuantity;
}

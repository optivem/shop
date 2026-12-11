package com.mycompany.myshop.backend.core.dtos;

import lombok.Data;

import java.math.BigDecimal;

/** One catalog product, as served by GET /api/products and GET /api/products/{sku}. */
@Data
public class ViewProductDetailsResponse {
    private String sku;
    private String title;
    private String description;
    private String brand;
    private String category;
    private BigDecimal price;
    // The shop's own URL for the product photo (GET /api/products/{sku}/image); null when the ERP has none.
    private String imageUrl;
    // Units in stock, from the ERP: never negative, 0 when the ERP does not say.
    private int availableQuantity;
}

package com.mycompany.myshop.backend.infrastructure.external.erp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class ErpProductDetailsResponse {
    private String id;
    private BigDecimal price;
    // Units the ERP has in stock; null when the ERP does not say.
    private Integer availableQuantity;
}

package com.mycompany.myshop.backend.infrastructure.external.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

// ignoreUnknown because the payment provider owns this shape and can add to it without telling us.
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
class PaymentPayResponse {
    private String status;
    private String paymentReference;
    private BigDecimal amount;
    private String reason;
}

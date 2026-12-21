package com.mycompany.myshop.backend.infrastructure.external.payment;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
class PaymentPayRequest {
    private BigDecimal amount;
    private String paymentToken;
}

package com.mycompany.myshop.backend.core.dtos.external;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** What the payment provider is asked to take: the amount and the token the customer pays with. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentPayRequest {
    private BigDecimal amount;
    private String paymentToken;
}

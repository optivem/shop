package com.mycompany.myshop.testkit.driver.port.external.payment.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayRequest {
    private BigDecimal amount;
    /** What the customer pays with. The simulator picks its outcome from it: tok_declined and tok_unavailable, anything else is approved. */
    private String paymentToken;
}

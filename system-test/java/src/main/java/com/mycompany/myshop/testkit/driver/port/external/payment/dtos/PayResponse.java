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
public class PayResponse {
    /** APPROVED or DECLINED. */
    private String status;
    private String paymentReference;
    private BigDecimal amount;
}

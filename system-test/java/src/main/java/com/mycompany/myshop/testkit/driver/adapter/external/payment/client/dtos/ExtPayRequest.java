package com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtPayRequest {
    private BigDecimal amount;
    private String paymentToken;
}

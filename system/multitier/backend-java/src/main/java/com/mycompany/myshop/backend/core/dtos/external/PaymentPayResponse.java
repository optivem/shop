package com.mycompany.myshop.backend.core.dtos.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/** The payment provider's answer: APPROVED with a payment reference, or DECLINED with a reason. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentPayResponse {
    public static final String APPROVED = "APPROVED";

    private String status;
    private String paymentReference;
    private BigDecimal amount;
    private String reason;

    public boolean approved() {
        return APPROVED.equals(status);
    }
}

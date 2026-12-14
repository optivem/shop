package com.mycompany.myshop.testkit.driver.port.external.email.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendEmailRequest {
    private String to;
    /** ORDER_PLACED, ORDER_CANCELLED or ORDER_DELIVERED. */
    private String type;
    private String orderNumber;
}

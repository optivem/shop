package com.mycompany.myshop.testkit.driver.port.external.email.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailResponse {
    private String id;
    private String to;
    private String type;
    private String orderNumber;
    /** SENT once the email service has recorded the message. */
    private String status;
}

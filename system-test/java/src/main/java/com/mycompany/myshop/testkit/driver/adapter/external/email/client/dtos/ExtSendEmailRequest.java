package com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtSendEmailRequest {
    private String to;
    private String type;
    private String orderNumber;
}

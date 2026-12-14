package com.mycompany.myshop.testkit.driver.adapter.external.email;

import com.mycompany.myshop.testkit.driver.adapter.external.email.client.BaseEmailClient;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtEmailResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtSendEmailRequest;
import com.mycompany.myshop.testkit.driver.port.external.email.EmailDriver;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.EmailResponse;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.SendEmailRequest;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.error.EmailErrorResponse;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BaseEmailDriver<C extends BaseEmailClient> implements EmailDriver {
    protected final C client;

    protected BaseEmailDriver(C client) {
        this.client = client;
    }

    @Override
    public void close() {
        Closer.close(client);
    }

    @Override
    public Result<Void, EmailErrorResponse> goToEmail() {
        return client.checkHealth()
                .mapError(ext -> new EmailErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<EmailResponse, EmailErrorResponse> send(SendEmailRequest request) {
        return client.send(toExt(request))
                .map(BaseEmailDriver::toPort)
                .mapError(ext -> new EmailErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<EmailResponse, EmailErrorResponse> findSent(String id) {
        return client.findSent(id)
                .map(BaseEmailDriver::toPort)
                .mapError(ext -> new EmailErrorResponse(ext.getMessage()));
    }

    protected static ExtSendEmailRequest toExt(SendEmailRequest request) {
        return ExtSendEmailRequest.builder()
                .to(request.getTo())
                .type(request.getType())
                .orderNumber(request.getOrderNumber())
                .build();
    }

    private static EmailResponse toPort(ExtEmailResponse ext) {
        return EmailResponse.builder()
                .id(ext.getId())
                .to(ext.getTo())
                .type(ext.getType())
                .orderNumber(ext.getOrderNumber())
                .status(ext.getStatus())
                .build();
    }
}

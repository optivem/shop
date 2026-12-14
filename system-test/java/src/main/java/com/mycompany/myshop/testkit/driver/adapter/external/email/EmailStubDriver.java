package com.mycompany.myshop.testkit.driver.adapter.external.email;

import com.mycompany.myshop.testkit.driver.adapter.external.email.client.EmailStubClient;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtEmailResponse;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.SendEmailRequest;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.error.EmailErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class EmailStubDriver extends BaseEmailDriver<EmailStubClient> {
    private static final String SENT = "SENT";

    public EmailStubDriver(String baseUrl) {
        super(new EmailStubClient(baseUrl));
    }

    @Override
    public void close() {
        client.removeStubs();
        super.close();
    }

    @Override
    public Result<Void, EmailErrorResponse> returnsAccepted(String id, SendEmailRequest request) {
        var ext = toExt(request);
        var response = ExtEmailResponse.builder()
                .id(id)
                .to(ext.getTo())
                .type(ext.getType())
                .orderNumber(ext.getOrderNumber())
                .status(SENT)
                .build();
        var sendStub = client.configureSend(response);
        if (sendStub.isFailure()) {
            return Result.failure(new EmailErrorResponse(sendStub.getError().getMessage()));
        }
        return client.configureFindSent(response)
                .mapError(error -> new EmailErrorResponse(error.getMessage()));
    }

    @Override
    public Result<Void, EmailErrorResponse> returnsUnavailable() {
        return client.configureUnavailable()
                .mapError(ext -> new EmailErrorResponse(ext.getMessage()));
    }
}

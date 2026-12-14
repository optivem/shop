package com.mycompany.myshop.testkit.driver.adapter.external.email;

import com.mycompany.myshop.testkit.driver.adapter.external.email.client.EmailRealClient;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.SendEmailRequest;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.error.EmailErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class EmailRealDriver extends BaseEmailDriver<EmailRealClient> {
    public EmailRealDriver(String baseUrl) {
        super(new EmailRealClient(baseUrl));
    }

    // The simulator is not configured by the tests: it picks the outcome from the recipient.
    @Override
    public Result<Void, EmailErrorResponse> returnsAccepted(String id, SendEmailRequest request) {
        return Result.success();
    }

    @Override
    public Result<Void, EmailErrorResponse> returnsUnavailable() {
        return Result.success();
    }
}

package com.mycompany.myshop.testkit.driver.port.external.email;

import com.mycompany.myshop.testkit.driver.port.external.email.dtos.EmailResponse;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.SendEmailRequest;
import com.mycompany.myshop.testkit.driver.port.external.email.dtos.error.EmailErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public interface EmailDriver extends AutoCloseable {
    Result<Void, EmailErrorResponse> goToEmail();

    Result<EmailResponse, EmailErrorResponse> send(SendEmailRequest request);

    /** Looks up a message the email service recorded, by the id it answered with. */
    Result<EmailResponse, EmailErrorResponse> findSent(String id);

    /** The next send is accepted and recorded under this id. The simulator is not configurable, so it does nothing there. */
    Result<Void, EmailErrorResponse> returnsAccepted(String id, SendEmailRequest request);

    /** The next sends find the email service unavailable. The simulator is not configurable, so it does nothing there. */
    Result<Void, EmailErrorResponse> returnsUnavailable();
}

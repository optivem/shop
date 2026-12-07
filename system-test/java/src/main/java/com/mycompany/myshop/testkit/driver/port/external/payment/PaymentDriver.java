package com.mycompany.myshop.testkit.driver.port.external.payment;

import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.PayRequest;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.PayResponse;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.error.PaymentErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public interface PaymentDriver extends AutoCloseable {
    Result<Void, PaymentErrorResponse> goToPayment();

    Result<PayResponse, PaymentErrorResponse> pay(PayRequest request);

    /** The next payments are approved with this reference. The real provider is not configurable, so it does nothing there. */
    Result<Void, PaymentErrorResponse> returnsApproved(String paymentReference);

    /** The next payments are declined. The real provider is not configurable, so it does nothing there. */
    Result<Void, PaymentErrorResponse> returnsDeclined();

    /** The next payments find the provider unavailable. The real provider is not configurable, so it does nothing there. */
    Result<Void, PaymentErrorResponse> returnsUnavailable();
}

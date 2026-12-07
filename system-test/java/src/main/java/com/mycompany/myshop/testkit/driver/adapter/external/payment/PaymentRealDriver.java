package com.mycompany.myshop.testkit.driver.adapter.external.payment;

import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.PaymentRealClient;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.error.PaymentErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class PaymentRealDriver extends BasePaymentDriver<PaymentRealClient> {
    public PaymentRealDriver(String baseUrl) {
        super(new PaymentRealClient(baseUrl));
    }

    // The simulator is not configured by the tests: it picks the outcome from the payment token.
    @Override
    public Result<Void, PaymentErrorResponse> returnsApproved(String paymentReference) {
        return Result.success();
    }

    @Override
    public Result<Void, PaymentErrorResponse> returnsDeclined() {
        return Result.success();
    }

    @Override
    public Result<Void, PaymentErrorResponse> returnsUnavailable() {
        return Result.success();
    }
}

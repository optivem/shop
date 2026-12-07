package com.mycompany.myshop.testkit.driver.adapter.external.payment;

import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.PaymentStubClient;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.ExtPayResponse;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.error.PaymentErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class PaymentStubDriver extends BasePaymentDriver<PaymentStubClient> {
    private static final String APPROVED = "APPROVED";
    private static final String DECLINED = "DECLINED";

    public PaymentStubDriver(String baseUrl) {
        super(new PaymentStubClient(baseUrl));
    }

    @Override
    public void close() {
        client.removeStubs();
        super.close();
    }

    @Override
    public Result<Void, PaymentErrorResponse> returnsApproved(String paymentReference) {
        var response = ExtPayResponse.builder().status(APPROVED).paymentReference(paymentReference).build();
        return client.configurePay(response)
                .mapError(ext -> new PaymentErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<Void, PaymentErrorResponse> returnsDeclined() {
        var response = ExtPayResponse.builder().status(DECLINED).reason("Card declined").build();
        return client.configurePay(response)
                .mapError(ext -> new PaymentErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<Void, PaymentErrorResponse> returnsUnavailable() {
        return client.configureUnavailable()
                .mapError(ext -> new PaymentErrorResponse(ext.getMessage()));
    }
}

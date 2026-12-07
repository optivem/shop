package com.mycompany.myshop.testkit.driver.adapter.external.payment;

import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.BasePaymentClient;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.ExtPayRequest;
import com.mycompany.myshop.testkit.driver.port.external.payment.PaymentDriver;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.PayRequest;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.PayResponse;
import com.mycompany.myshop.testkit.driver.port.external.payment.dtos.error.PaymentErrorResponse;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BasePaymentDriver<C extends BasePaymentClient> implements PaymentDriver {
    protected final C client;

    protected BasePaymentDriver(C client) {
        this.client = client;
    }

    @Override
    public void close() {
        Closer.close(client);
    }

    @Override
    public Result<Void, PaymentErrorResponse> goToPayment() {
        return client.checkHealth()
                .mapError(ext -> new PaymentErrorResponse(ext.getMessage()));
    }

    @Override
    public Result<PayResponse, PaymentErrorResponse> pay(PayRequest request) {
        var extRequest = ExtPayRequest.builder()
                .amount(request.getAmount())
                .paymentToken(request.getPaymentToken())
                .build();
        return client.pay(extRequest)
                .map(ext -> PayResponse.builder()
                        .status(ext.getStatus())
                        .paymentReference(ext.getPaymentReference())
                        .amount(ext.getAmount())
                        .build())
                .mapError(ext -> new PaymentErrorResponse(ext.getMessage()));
    }
}

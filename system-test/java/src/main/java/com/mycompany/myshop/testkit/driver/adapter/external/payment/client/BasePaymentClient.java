package com.mycompany.myshop.testkit.driver.adapter.external.payment.client;

import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.ExtPayRequest;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.ExtPayResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.error.ExtPaymentErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.JsonHttpClient;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BasePaymentClient implements AutoCloseable {
    private static final String HEALTH_ENDPOINT = "/health";
    private static final String PAYMENTS_ENDPOINT = "/api/payments";

    protected final JsonHttpClient<ExtPaymentErrorResponse> httpClient;

    protected BasePaymentClient(String baseUrl) {
        this.httpClient = new JsonHttpClient<>(baseUrl, ExtPaymentErrorResponse.class);
    }

    @Override
    public void close() {
        Closer.close(httpClient);
    }

    public Result<Void, ExtPaymentErrorResponse> checkHealth() {
        return httpClient.get(HEALTH_ENDPOINT);
    }

    public Result<ExtPayResponse, ExtPaymentErrorResponse> pay(ExtPayRequest request) {
        return httpClient.post(PAYMENTS_ENDPOINT, request, ExtPayResponse.class);
    }
}

package com.mycompany.myshop.testkit.driver.adapter.external.payment.client;

import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.ExtPayResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.payment.client.dtos.error.ExtPaymentErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.HttpStatus;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.wiremock.JsonWireMockClient;
import com.mycompany.myshop.testkit.common.Result;

public class PaymentStubClient extends BasePaymentClient {
    private static final String WIREMOCK_PAYMENTS_ENDPOINT = "/payment/api/payments";

    private final JsonWireMockClient wireMockClient;

    public PaymentStubClient(String baseUrl) {
        super(baseUrl);
        this.wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Result<Void, ExtPaymentErrorResponse> configurePay(ExtPayResponse response) {
        return wireMockClient.stubPost(WIREMOCK_PAYMENTS_ENDPOINT, HttpStatus.OK, response)
                .mapError(ExtPaymentErrorResponse::new);
    }

    public Result<Void, ExtPaymentErrorResponse> configureUnavailable() {
        return wireMockClient.stubPost(WIREMOCK_PAYMENTS_ENDPOINT, HttpStatus.SERVICE_UNAVAILABLE,
                        new ExtPaymentErrorResponse("Payment provider is temporarily unavailable"))
                .mapError(ExtPaymentErrorResponse::new);
    }

    public void removeStubs() {
        wireMockClient.removeStubs();
    }
}

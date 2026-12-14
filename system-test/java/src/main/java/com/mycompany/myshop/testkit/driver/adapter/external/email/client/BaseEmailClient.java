package com.mycompany.myshop.testkit.driver.adapter.external.email.client;

import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtEmailResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtSendEmailRequest;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.error.ExtEmailErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.JsonHttpClient;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BaseEmailClient implements AutoCloseable {
    private static final String HEALTH_ENDPOINT = "/health";
    private static final String EMAILS_ENDPOINT = "/api/emails";

    protected final JsonHttpClient<ExtEmailErrorResponse> httpClient;

    protected BaseEmailClient(String baseUrl) {
        this.httpClient = new JsonHttpClient<>(baseUrl, ExtEmailErrorResponse.class);
    }

    @Override
    public void close() {
        Closer.close(httpClient);
    }

    public Result<Void, ExtEmailErrorResponse> checkHealth() {
        return httpClient.get(HEALTH_ENDPOINT);
    }

    public Result<ExtEmailResponse, ExtEmailErrorResponse> send(ExtSendEmailRequest request) {
        return httpClient.post(EMAILS_ENDPOINT, request, ExtEmailResponse.class);
    }

    public Result<ExtEmailResponse, ExtEmailErrorResponse> findSent(String id) {
        return httpClient.get(EMAILS_ENDPOINT + "/" + id, ExtEmailResponse.class);
    }
}

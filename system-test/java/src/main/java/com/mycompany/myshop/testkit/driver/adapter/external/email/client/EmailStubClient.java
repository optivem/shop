package com.mycompany.myshop.testkit.driver.adapter.external.email.client;

import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.ExtEmailResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.email.client.dtos.error.ExtEmailErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.HttpStatus;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.wiremock.JsonWireMockClient;
import com.mycompany.myshop.testkit.common.Result;

public class EmailStubClient extends BaseEmailClient {
    private static final String WIREMOCK_EMAILS_ENDPOINT = "/email/api/emails";

    private final JsonWireMockClient wireMockClient;

    public EmailStubClient(String baseUrl) {
        super(baseUrl);
        this.wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Result<Void, ExtEmailErrorResponse> configureSend(ExtEmailResponse response) {
        return wireMockClient.stubPost(WIREMOCK_EMAILS_ENDPOINT, HttpStatus.ACCEPTED, response)
                .mapError(ExtEmailErrorResponse::new);
    }

    public Result<Void, ExtEmailErrorResponse> configureFindSent(ExtEmailResponse response) {
        return wireMockClient.stubGet(WIREMOCK_EMAILS_ENDPOINT + "/" + response.getId(), HttpStatus.OK, response)
                .mapError(ExtEmailErrorResponse::new);
    }

    public Result<Void, ExtEmailErrorResponse> configureUnavailable() {
        return wireMockClient.stubPost(WIREMOCK_EMAILS_ENDPOINT, HttpStatus.SERVICE_UNAVAILABLE,
                        new ExtEmailErrorResponse("Email service is temporarily unavailable"))
                .mapError(ExtEmailErrorResponse::new);
    }

    public void removeStubs() {
        wireMockClient.removeStubs();
    }
}

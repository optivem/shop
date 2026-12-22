package com.mycompany.myshop.testkit.driver.adapter.external.carrier.client;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtShipmentResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.error.ExtCarrierErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.HttpStatus;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.wiremock.JsonWireMockClient;
import com.mycompany.myshop.testkit.common.Result;

public class CarrierStubClient extends BaseCarrierClient {
    private static final String WIREMOCK_SHIPMENTS_ENDPOINT = "/carrier/api/shipments";

    private final JsonWireMockClient wireMockClient;

    public CarrierStubClient(String baseUrl) {
        super(baseUrl);
        this.wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Result<Void, ExtCarrierErrorResponse> configureCreateShipment(ExtShipmentResponse response) {
        return wireMockClient.stubPost(WIREMOCK_SHIPMENTS_ENDPOINT, HttpStatus.CREATED, response)
                .mapError(ExtCarrierErrorResponse::new);
    }

    /** Answers only the create request for this order, so shipments created in parallel keep their own answers. */
    public Result<Void, ExtCarrierErrorResponse> configureCreateShipmentFor(String orderNumber, ExtShipmentResponse response) {
        return wireMockClient.stubPostWithJsonField(WIREMOCK_SHIPMENTS_ENDPOINT, "$.orderNumber", orderNumber, HttpStatus.CREATED, response)
                .mapError(ExtCarrierErrorResponse::new);
    }

    public Result<Void, ExtCarrierErrorResponse> configureCreateShipmentUnavailable() {
        return wireMockClient.stubPost(WIREMOCK_SHIPMENTS_ENDPOINT, HttpStatus.SERVICE_UNAVAILABLE,
                        new ExtCarrierErrorResponse("Carrier is temporarily unavailable"))
                .mapError(ExtCarrierErrorResponse::new);
    }

    public Result<Void, ExtCarrierErrorResponse> configureGetShipment(ExtShipmentResponse response) {
        return wireMockClient.stubGet(WIREMOCK_SHIPMENTS_ENDPOINT + "/" + response.getTrackingNumber(), HttpStatus.OK, response)
                .mapError(ExtCarrierErrorResponse::new);
    }

    public void removeStubs() {
        wireMockClient.removeStubs();
    }
}

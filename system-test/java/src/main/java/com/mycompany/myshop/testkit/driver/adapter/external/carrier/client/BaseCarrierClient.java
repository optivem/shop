package com.mycompany.myshop.testkit.driver.adapter.external.carrier.client;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtCreateShipmentRequest;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.ExtShipmentResponse;
import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.error.ExtCarrierErrorResponse;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.http.JsonHttpClient;
import com.mycompany.myshop.testkit.common.Closer;
import com.mycompany.myshop.testkit.common.Result;

public abstract class BaseCarrierClient implements AutoCloseable {
    private static final String HEALTH_ENDPOINT = "/health";
    private static final String SHIPMENTS_ENDPOINT = "/api/shipments";

    protected final JsonHttpClient<ExtCarrierErrorResponse> httpClient;

    protected BaseCarrierClient(String baseUrl) {
        this.httpClient = new JsonHttpClient<>(baseUrl, ExtCarrierErrorResponse.class);
    }

    @Override
    public void close() {
        Closer.close(httpClient);
    }

    public Result<Void, ExtCarrierErrorResponse> checkHealth() {
        return httpClient.get(HEALTH_ENDPOINT);
    }

    public Result<ExtShipmentResponse, ExtCarrierErrorResponse> createShipment(ExtCreateShipmentRequest request) {
        return httpClient.post(SHIPMENTS_ENDPOINT, request, ExtShipmentResponse.class);
    }

    public Result<ExtShipmentResponse, ExtCarrierErrorResponse> getShipment(String trackingNumber) {
        return httpClient.get(SHIPMENTS_ENDPOINT + "/" + trackingNumber, ExtShipmentResponse.class);
    }
}

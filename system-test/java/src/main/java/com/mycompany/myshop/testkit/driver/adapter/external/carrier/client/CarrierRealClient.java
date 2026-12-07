package com.mycompany.myshop.testkit.driver.adapter.external.carrier.client;

import com.mycompany.myshop.testkit.driver.adapter.external.carrier.client.dtos.error.ExtCarrierErrorResponse;
import com.mycompany.myshop.testkit.common.Result;

public class CarrierRealClient extends BaseCarrierClient {
    public CarrierRealClient(String baseUrl) {
        super(baseUrl);
    }

    /** A simulator-only control: tells the simulator the shipment was delivered, as the real carrier would report it. */
    public Result<Void, ExtCarrierErrorResponse> markDelivered(String trackingNumber) {
        return httpClient.post("/api/shipments/" + trackingNumber + "/deliver");
    }
}

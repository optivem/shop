package com.mycompany.myshop.backend.testkit.driver.adapter.api;

import com.mycompany.myshop.backend.usecases.queries.coupon.BrowseCouponsResponse;
import com.mycompany.myshop.backend.testkit.driver.port.MyShopDriver;
import com.mycompany.myshop.backend.usecases.queries.order.BrowseOrderHistoryResponse;
import com.mycompany.myshop.backend.usecases.commands.order.PlaceOrderRequest;
import com.mycompany.myshop.backend.usecases.commands.coupon.PublishCouponRequest;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

public class BackendDriver implements MyShopDriver {

    private final RestClient restClient;

    public BackendDriver(RestClient restClient) {
        this.restClient = restClient;
    }

    public ResponseEntity<String> placeOrder(PlaceOrderRequest request) {
        return post("/api/orders", request, String.class);
    }

    public ResponseEntity<String> placeOrderRaw(String json) {
        return post("/api/orders", json, String.class);
    }

    public ResponseEntity<String> viewOrder(String orderNumber) {
        return restClient.get().uri("/api/orders/" + orderNumber).retrieve().toEntity(String.class);
    }

    public ResponseEntity<String> cancelOrder(String orderNumber) {
        return restClient.post().uri("/api/orders/" + orderNumber + "/cancel").retrieve().toEntity(String.class);
    }

    public ResponseEntity<BrowseOrderHistoryResponse> browseOrderHistory() {
        return restClient.get().uri("/api/orders").retrieve().toEntity(BrowseOrderHistoryResponse.class);
    }

    public ResponseEntity<Void> publishCoupon(PublishCouponRequest request) {
        return post("/api/coupons", request, Void.class);
    }

    public ResponseEntity<BrowseCouponsResponse> browseCoupons() {
        return restClient.get().uri("/api/coupons").retrieve().toEntity(BrowseCouponsResponse.class);
    }

    public ResponseEntity<Map<String, String>> checkHealth() {
        return restClient.get().uri("/health").retrieve()
            .toEntity(new ParameterizedTypeReference<Map<String, String>>() {});
    }

    private <T> ResponseEntity<T> post(String path, Object body, Class<T> responseType) {
        return restClient.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body)
            .retrieve().toEntity(responseType);
    }
}

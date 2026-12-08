package com.mycompany.myshop.backend.component.legacy;

import org.springframework.http.MediaType;
import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.core.dtos.BrowseCouponsResponse;
import com.mycompany.myshop.backend.core.dtos.PublishCouponRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * "Before" of the SUT-side driver refactor: the publish + browse coupon flow driven by raw, inlined
 * {@code restTemplate} calls. The {@code latest/} twin drives the identical scenario through the
 * scenario DSL. Coupon touches no external systems, so this pair's only contrast is SUT-side (raw
 * {@code restTemplate} here vs the scenario DSL there); the order twins, which have externals,
 * additionally vary the external-stub style.
 *
 * <p>Publish returns 204 No Content with no body — this is the real contract the system tests verify,
 * and the reason the frontend consumer pact's publish-coupon interaction (which expects 201 +
 * {code}) is excluded from provider verification pending a frontend fix.
 */
class CouponComponentTest extends BaseComponentTest {

    @Test
    void publishReturnsNoContentThenBrowseListsCoupon() {
        var request = new PublishCouponRequest();
        request.setCode("SAVE10");
        request.setDiscountRate(new BigDecimal("0.20"));
        request.setUsageLimit(100);

        var publish = restClient.post().uri("/api/coupons").contentType(MediaType.APPLICATION_JSON).body(request).retrieve().toEntity(Void.class);
        assertThat(publish.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        var browse = restClient.get().uri("/api/coupons").retrieve().toEntity(BrowseCouponsResponse.class);
        assertThat(browse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(browse.getBody()).isNotNull();
        assertThat(browse.getBody().getCoupons())
            .extracting(BrowseCouponsResponse.BrowseCouponsItemResponse::getCode)
            .contains("SAVE10");
    }
}

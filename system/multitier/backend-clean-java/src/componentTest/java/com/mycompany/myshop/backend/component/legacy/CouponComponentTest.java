package com.mycompany.myshop.backend.component.legacy;

import org.springframework.http.MediaType;
import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.usecases.queries.coupon.BrowseCouponsItemResponse;
import com.mycompany.myshop.backend.usecases.queries.coupon.BrowseCouponsResponse;
import com.mycompany.myshop.backend.usecases.commands.coupon.PublishCouponRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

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
        assertThat(browse.getBody().coupons())
            .extracting(BrowseCouponsItemResponse::code)
            .contains("SAVE10");
    }
}

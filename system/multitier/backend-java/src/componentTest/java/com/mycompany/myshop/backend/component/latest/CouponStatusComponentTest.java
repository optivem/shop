package com.mycompany.myshop.backend.component.latest;

import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.backendtest.configuration.TestAuthConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

/**
 * Browse answers each coupon with a status worked out against the Clock's time: Not Yet Valid before
 * the valid-from time, Expired after the valid-to time, Limit Reached once used up, otherwise Active.
 * The dates are far enough from any clock reading for the answer not to depend on the stubbed time.
 */
class CouponStatusComponentTest extends BaseComponentTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "STATUS-ACTIVE | | | Active",
        "STATUS-FUTURE | \"validFrom\":\"2099-01-01T00:00:00Z\", | | Not Yet Valid",
        "STATUS-PAST | \"validFrom\":\"2000-01-01T00:00:00Z\", | \"validTo\":\"2000-12-31T23:59:59Z\", | Expired"
    })
    void browseShowsTheStatusOfACoupon(String code, String validFrom, String validTo, String status) {
        var body = "{" + (validFrom == null ? "" : validFrom) + (validTo == null ? "" : validTo)
            + "\"code\":\"" + code + "\",\"discountRate\":\"0.10\"}";
        rawClient().post().uri("/api/coupons")
            .headers(h -> h.setBearerAuth(TestAuthConfiguration.ADMIN_TOKEN))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve().toBodilessEntity();

        var listed = rawClient().get().uri("/api/coupons?size=100")
            .headers(h -> h.setBearerAuth(TestAuthConfiguration.ADMIN_TOKEN))
            .retrieve().body(String.class);

        assertThat(listed).containsPattern("\"code\":\"" + code + "\"[^}]*\"status\":\"" + status + "\"");
    }
}

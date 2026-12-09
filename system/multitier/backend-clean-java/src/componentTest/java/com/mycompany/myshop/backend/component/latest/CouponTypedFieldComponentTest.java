package com.mycompany.myshop.backend.component.latest;

import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.backendtest.configuration.TestTokens;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/**
 * An empty string on a typed optional coupon field (a date or a number) is a malformed value, not a
 * missing one: publish answers with a validation problem naming the field. Absent or null stays valid.
 */
class CouponTypedFieldComponentTest extends BaseComponentTest {

    @ParameterizedTest
    @CsvSource({
        "validFrom, Valid from must be a valid date-time",
        "validTo, Valid to must be a valid date-time",
        "usageLimit, Usage limit must be an integer"
    })
    void publishRejectsAnEmptyStringForATypedField(String field, String message) {
        var response = rawClient().post().uri("/api/coupons")
            .headers(h -> h.setBearerAuth(TestTokens.ADMIN_TOKEN))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"code\":\"EMPTY-" + field + "\",\"discountRate\":\"0.10\",\"" + field + "\":\"\"}")
            .retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody())
            .contains("\"field\":\"" + field + "\"")
            .contains("\"message\":\"" + message + "\"");
    }

    @org.junit.jupiter.api.Test
    void publishRejectsAValidToBeforeValidFrom() {
        var response = rawClient().post().uri("/api/coupons")
            .headers(h -> h.setBearerAuth(TestTokens.ADMIN_TOKEN))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"code\":\"REVERSED-PERIOD\",\"discountRate\":\"0.10\",\"validFrom\":\"2025-08-31T23:59:59Z\","
                + "\"validTo\":\"2025-06-01T00:00:00Z\"}")
            .retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody())
            .contains("\"field\":\"validTo\"")
            .contains("\"message\":\"Valid to must not be before valid from\"");
    }

    @org.junit.jupiter.api.Test
    void publishStillAcceptsWellFormedTypedFieldsAndAbsentOnes() {
        var wellFormed = rawClient().post().uri("/api/coupons")
            .headers(h -> h.setBearerAuth(TestTokens.ADMIN_TOKEN))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"code\":\"WELL-FORMED\",\"discountRate\":\"0.10\",\"validFrom\":\"2024-06-01T00:00:00Z\","
                + "\"validTo\":\"2024-08-31T23:59:59Z\",\"usageLimit\":\"5\"}")
            .retrieve().toBodilessEntity();
        var absent = rawClient().post().uri("/api/coupons")
            .headers(h -> h.setBearerAuth(TestTokens.ADMIN_TOKEN))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"code\":\"ABSENT\",\"discountRate\":0.10,\"validFrom\":null,\"usageLimit\":7}")
            .retrieve().toBodilessEntity();

        assertThat(wellFormed.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(absent.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}

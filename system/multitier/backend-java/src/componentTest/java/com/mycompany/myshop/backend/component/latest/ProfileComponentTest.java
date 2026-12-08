package com.mycompany.myshop.backend.component.latest;

import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import com.mycompany.myshop.backend.backendtest.configuration.TestAuthConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

// The signed-in customer's profile (UC-010), keyed by the token subject.
class ProfileComponentTest extends BaseComponentTest {

    private static final String PROFILE = "/api/account/profile";

    private static final String VALID = """
        {"firstName":"  Ann ","lastName":"Lee","street":"1 Main St","postalCode":"10001","city":"Berlin","country":"DE"}""";

    private org.springframework.http.ResponseEntity<String> view(String token) {
        return rawClient().get().uri(PROFILE).headers(h -> h.setBearerAuth(token)).retrieve().toEntity(String.class);
    }

    private org.springframework.http.ResponseEntity<String> update(String token, String json) {
        return rawClient().put().uri(PROFILE).headers(h -> h.setBearerAuth(token))
            .contentType(MediaType.APPLICATION_JSON).body(json).retrieve().toEntity(String.class);
    }

    @Test
    void profileBeforeSavingIsEmptyAndTheAddressIsBlank() {
        var response = view(TestAuthConfiguration.OTHER_CUSTOMER_TOKEN);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var profile = objectMapper.readTree(response.getBody());
        assertThat(profile.path("street").asString("")).isEmpty();
        assertThat(profile.path("city").asString("")).isEmpty();
    }

    @Test
    void updateSavesTheTrimmedProfileAndViewReturnsIt() {
        var saved = update(TestAuthConfiguration.CUSTOMER_TOKEN, VALID);

        assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        var profile = objectMapper.readTree(view(TestAuthConfiguration.CUSTOMER_TOKEN).getBody());
        assertThat(profile.get("firstName").asString()).isEqualTo("Ann");
        assertThat(profile.get("lastName").asString()).isEqualTo("Lee");
        assertThat(profile.get("street").asString()).isEqualTo("1 Main St");
        assertThat(profile.get("postalCode").asString()).isEqualTo("10001");
        assertThat(profile.get("city").asString()).isEqualTo("Berlin");
        assertThat(profile.get("country").asString()).isEqualTo("DE");
        assertThat(objectMapper.readTree(saved.getBody()).get("firstName").asString()).isEqualTo("Ann");
    }

    @Test
    void updatingTwiceOverwritesTheEarlierProfile() {
        update(TestAuthConfiguration.CUSTOMER_TOKEN, VALID);
        update(TestAuthConfiguration.CUSTOMER_TOKEN, VALID.replace("Berlin", "Munich"));

        var profile = objectMapper.readTree(view(TestAuthConfiguration.CUSTOMER_TOKEN).getBody());
        assertThat(profile.get("city").asString()).isEqualTo("Munich");
    }

    @Test
    void profilesAreKeptPerCustomer() {
        update(TestAuthConfiguration.CUSTOMER_TOKEN, VALID);

        var other = objectMapper.readTree(view(TestAuthConfiguration.OTHER_CUSTOMER_TOKEN).getBody());
        assertThat(other.path("city").asString("")).isEmpty();
    }

    @Test
    void updateWithUnsupportedCountryIsRejected() {
        var response = update(TestAuthConfiguration.CUSTOMER_TOKEN, VALID.replace("\"DE\"", "\"FR\""));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("Country must be US, DE or GB");
    }

    @Test
    void updateWithMissingFieldsIsRejected() {
        var response = update(TestAuthConfiguration.CUSTOMER_TOKEN, "{\"firstName\":\"\"}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("First name is required").contains("City is required");
    }

    @Test
    void profileWithoutTokenIsUnauthorized() {
        var response = rawClient().get().uri(PROFILE).retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}

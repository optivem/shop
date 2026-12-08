package com.mycompany.myshop.backend.component.latest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.mycompany.myshop.backend.BaseComponentTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

// The public catalog: the backend proxies the ERP's product list, details and photo.
class ProductComponentTest extends BaseComponentTest {

    private static final String WITH_IMAGE = """
        {"id":"HP-15","title":"HP 15","description":"A laptop","price":499.99,"category":"Laptops","brand":"HP","imageUrl":"/erp/images/HP-15.jpg"}""";
    private static final String WITHOUT_IMAGE = """
        {"id":"BARE-1","title":"Bare","description":"No photo","price":1.50,"category":"Misc","brand":"None"}""";

    private org.springframework.http.ResponseEntity<String> getJson(String path) {
        return rawClient().get().uri(path).retrieve().toEntity(String.class);
    }

    @Test
    void browseProductsListsTheErpCatalogWithProxiedImageLinks() {
        ERP.stubFor(get(urlEqualTo("/api/products")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody("[" + WITH_IMAGE + "," + WITHOUT_IMAGE + "]")));

        var response = getJson("/api/products");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var products = objectMapper.readTree(response.getBody());
        assertThat(products).hasSize(2);
        assertThat(products.get(0).get("sku").asString()).isEqualTo("HP-15");
        assertThat(products.get(0).get("title").asString()).isEqualTo("HP 15");
        assertThat(products.get(0).get("description").asString()).isEqualTo("A laptop");
        assertThat(products.get(0).get("brand").asString()).isEqualTo("HP");
        assertThat(products.get(0).get("category").asString()).isEqualTo("Laptops");
        assertThat(products.get(0).get("price").asString()).isEqualTo("499.99");
        assertThat(products.get(0).get("imageUrl").asString()).isEqualTo("/api/products/HP-15/image");
        assertThat(products.get(1).get("sku").asString()).isEqualTo("BARE-1");
        assertThat(products.get(1).get("imageUrl").isNull()).isTrue();
    }

    @Test
    void viewProductReturnsTheProductDetails() {
        ERP.stubFor(get(urlEqualTo("/api/products/HP-15")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITH_IMAGE)));

        var response = getJson("/api/products/HP-15");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var product = objectMapper.readTree(response.getBody());
        assertThat(product.get("sku").asString()).isEqualTo("HP-15");
        assertThat(product.get("title").asString()).isEqualTo("HP 15");
        assertThat(product.get("price").asString()).isEqualTo("499.99");
        assertThat(product.get("imageUrl").asString()).isEqualTo("/api/products/HP-15/image");
    }

    @Test
    void viewProductWithoutImageHasNoImageLink() {
        ERP.stubFor(get(urlEqualTo("/api/products/BARE-1")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITHOUT_IMAGE)));

        var product = objectMapper.readTree(getJson("/api/products/BARE-1").getBody());

        assertThat(product.get("imageUrl").isNull()).isTrue();
    }

    @Test
    void viewMissingProductIsNotFound() {
        ERP.stubFor(get(urlEqualTo("/api/products/NOPE")).willReturn(aResponse().withStatus(404)));

        var response = getJson("/api/products/NOPE");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("Product NOPE does not exist.");
    }

    @Test
    void imageIsProxiedFromTheErpWithItsContentType() {
        ERP.stubFor(get(urlEqualTo("/api/products/HP-15")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITH_IMAGE)));
        ERP.stubFor(get(urlEqualTo("/erp/images/HP-15.jpg")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "image/jpeg").withBody(new byte[] {1, 2, 3})));

        var response = rawClient().get().uri("/api/products/HP-15/image").retrieve().toEntity(byte[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(response.getBody()).containsExactly(1, 2, 3);
    }

    @Test
    void imageOfProductWithoutPhotoIsRejected() {
        ERP.stubFor(get(urlEqualTo("/api/products/BARE-1")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITHOUT_IMAGE)));

        var response = getJson("/api/products/BARE-1/image");

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
        assertThat(response.getBody()).contains("Product BARE-1 has no image.");
    }

    @Test
    void imageOfMissingProductIsRejected() {
        ERP.stubFor(get(urlEqualTo("/api/products/NOPE")).willReturn(aResponse().withStatus(404)));

        var response = getJson("/api/products/NOPE/image");

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
        assertThat(response.getBody()).contains("Product NOPE does not exist.");
    }

    @Test
    void imageMissingAtTheErpIsRejected() {
        ERP.stubFor(get(urlEqualTo("/api/products/HP-15")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITH_IMAGE)));
        ERP.stubFor(get(urlEqualTo("/erp/images/HP-15.jpg")).willReturn(aResponse().withStatus(404)));

        var response = getJson("/api/products/HP-15/image");

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
        assertThat(response.getBody()).contains("Image of product HP-15 does not exist.");
    }

    private void assertErpUnavailable(org.springframework.http.ResponseEntity<String> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isNotBlank();
        var problem = objectMapper.readTree(response.getBody());
        assertThat(problem.get("status").asInt()).isEqualTo(503);
        assertThat(problem.get("title").asString()).isEqualTo("Service Unavailable");
        assertThat(problem.get("timestamp").isNull()).isFalse();
    }

    @Test
    void browseProductsWhenTheErpFailsIsServiceUnavailable() {
        ERP.stubFor(get(urlEqualTo("/api/products")).willReturn(aResponse().withStatus(500)));

        assertErpUnavailable(getJson("/api/products"));
    }

    @Test
    void viewProductWhenTheErpFailsIsServiceUnavailable() {
        ERP.stubFor(get(urlEqualTo("/api/products/HP-15")).willReturn(aResponse().withStatus(500)));

        assertErpUnavailable(getJson("/api/products/HP-15"));
    }

    @Test
    void imageWhenTheErpFailsIsServiceUnavailable() {
        ERP.stubFor(get(urlEqualTo("/api/products/HP-15")).willReturn(aResponse().withStatus(200)
            .withHeader("Content-Type", "application/json").withBody(WITH_IMAGE)));
        ERP.stubFor(get(urlEqualTo("/erp/images/HP-15.jpg")).willReturn(aResponse().withStatus(500)));

        assertErpUnavailable(getJson("/api/products/HP-15/image"));
    }

    @Test
    void browseProductsWithUnreadableErpBodyIsServiceUnavailable() {
        ERP.stubFor(get(urlEqualTo("/api/products")).willReturn(aResponse().withStatus(200).withBody("not json")));

        assertErpUnavailable(getJson("/api/products"));
    }
}

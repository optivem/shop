package com.mycompany.myshop.testkit.dsl.core.usecase.external.erp.usecases;

import com.mycompany.myshop.testkit.driver.port.external.erp.dtos.GetProductResponse;
import com.mycompany.myshop.testkit.common.Converter;
import com.mycompany.myshop.testkit.dsl.core.shared.ResponseVerification;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

public class GetProductVerification extends ResponseVerification<GetProductResponse> {
    public GetProductVerification(GetProductResponse response, UseCaseContext context) {
        super(response, context);
    }

    public GetProductVerification sku(String skuParamAlias) {
        var expectedSku = getContext().getParamValue(skuParamAlias);
        var actualSku = getResponse().getSku();
        assertThat(actualSku)
                .withFailMessage("Expected SKU to be '%s', but was '%s'", expectedSku, actualSku)
                .isEqualTo(expectedSku);
        return this;
    }

    public GetProductVerification price(BigDecimal expectedPrice) {
        var actualPrice = getResponse().getPrice();
        assertThat(actualPrice)
                .withFailMessage("Expected price to be %s, but was %s", expectedPrice, actualPrice)
                .isEqualByComparingTo(expectedPrice);
        return this;
    }

    public GetProductVerification price(String expectedPrice) {
        return price(Converter.toBigDecimal(expectedPrice));
    }

    public GetProductVerification hasAvailableQuantity() {
        var actualAvailableQuantity = getResponse().getAvailableQuantity();
        assertThat(actualAvailableQuantity)
                .withFailMessage("Expected product '%s' to have a non-negative available quantity, but was %s",
                        getResponse().getSku(), actualAvailableQuantity)
                .isNotNull()
                .isGreaterThanOrEqualTo(0);
        return this;
    }

    public GetProductVerification title(String expectedTitle) {
        var actualTitle = getResponse().getTitle();
        assertThat(actualTitle)
                .withFailMessage("Expected title to be '%s', but was '%s'", expectedTitle, actualTitle)
                .isEqualTo(expectedTitle);
        return this;
    }

    public GetProductVerification description(String expectedDescription) {
        var actualDescription = getResponse().getDescription();
        assertThat(actualDescription)
                .withFailMessage("Expected description to be '%s', but was '%s'", expectedDescription, actualDescription)
                .isEqualTo(expectedDescription);
        return this;
    }

    public GetProductVerification category(String expectedCategory) {
        var actualCategory = getResponse().getCategory();
        assertThat(actualCategory)
                .withFailMessage("Expected category to be '%s', but was '%s'", expectedCategory, actualCategory)
                .isEqualTo(expectedCategory);
        return this;
    }

    public GetProductVerification brand(String expectedBrand) {
        var actualBrand = getResponse().getBrand();
        assertThat(actualBrand)
                .withFailMessage("Expected brand to be '%s', but was '%s'", expectedBrand, actualBrand)
                .isEqualTo(expectedBrand);
        return this;
    }

    public GetProductVerification imageUrl(String expectedImageUrl) {
        var actualImageUrl = getResponse().getImageUrl();
        assertThat(actualImageUrl)
                .withFailMessage("Expected image URL to be '%s', but was '%s'", expectedImageUrl, actualImageUrl)
                .isEqualTo(expectedImageUrl);
        return this;
    }

    public GetProductVerification weight(String expectedWeight) {
        var expected = Converter.toBigDecimal(expectedWeight);
        var actualWeight = getResponse().getWeight();
        assertThat(actualWeight)
                .withFailMessage("Expected weight to be %s, but was %s", expected, actualWeight)
                .isNotNull()
                .isEqualByComparingTo(expected);
        return this;
    }

    public GetProductVerification hasImageUrl() {
        var actualImageUrl = getResponse().getImageUrl();
        assertThat(actualImageUrl)
                .withFailMessage("Expected product '%s' to have an image URL, but it had none", getResponse().getSku())
                .isNotBlank();
        return this;
    }
}

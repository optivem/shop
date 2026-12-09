package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.commons.providers.EmptyArgumentsProvider;
import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.optivem.testing.Channel;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.ValueSource;

import static com.mycompany.myshop.systemtest.commons.constants.ErrorMessages.PERMISSION_DENIED;
import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.EMPTY_STRING;

class PublishCouponNegativeTest extends BaseAcceptanceTest {
    @Tag("UC-004.7")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @ValueSource(strings = {"0.0", "-0.01", "-0.15"})
    void cannotPublishCouponWithZeroOrNegativeDiscount(String discountRate) {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-COUPON")
                    .withDiscountRate(discountRate)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("discountRate", "Discount rate must be greater than 0.00");
    }

    @Tag("UC-004.7")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @ValueSource(strings = {"1.01", "2.00"})
    void cannotPublishCouponWithDiscountGreaterThan100percent(String discountRate) {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-COUPON")
                    .withDiscountRate(discountRate)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("discountRate", "Discount rate must be at most 1.00");
    }

    @Tag("UC-004.8")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @ValueSource(strings = {"0", "-1", "-100"})
    void cannotPublishCouponWithZeroOrNegativeUsageLimit(String usageLimit) {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-LIMIT")
                    .withDiscountRate("0.15")
                    .withUsageLimit(usageLimit)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("usageLimit", "Usage limit must be positive");
    }

    @Tag("UC-004.6")
    @TestTemplate
    @Channel(ChannelType.API)
    @ArgumentsSource(EmptyArgumentsProvider.class)
    void shouldRejectCouponWithBlankCode(String code) {
        scenario
                .when().publishCoupon()
                    .withCouponCode(code)
                    .withDiscountRate("0.10")
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("code", "Coupon code must not be blank");
    }

    @Tag("UC-004.10")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithEmptyValidFrom() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-OPTIONAL")
                    .withDiscountRate("0.15")
                    .withValidFrom(EMPTY_STRING)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("validFrom", "Valid from must be a valid date-time");
    }

    @Tag("UC-004.10")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithEmptyValidTo() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-OPTIONAL")
                    .withDiscountRate("0.15")
                    .withValidTo(EMPTY_STRING)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("validTo", "Valid to must be a valid date-time");
    }

    @Tag("UC-004.10")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithUnparseableValidFrom() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-OPTIONAL")
                    .withDiscountRate("0.15")
                    .withValidFrom("abc")
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("validFrom", "Valid from must be a valid date-time");
    }

    @Tag("UC-004.10")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithUnparseableValidTo() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-OPTIONAL")
                    .withDiscountRate("0.15")
                    .withValidTo("abc")
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("validTo", "Valid to must be a valid date-time");
    }

    @Tag("UC-004.11")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithValidToBeforeValidFrom() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-PERIOD")
                    .withDiscountRate("0.15")
                    .withValidFrom("2025-08-31T23:59:59Z")
                    .withValidTo("2025-06-01T00:00:00Z")
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("validTo", "Valid to must not be before valid from");
    }

    @Tag("UC-004.10")
    @TestTemplate
    @Channel(ChannelType.API)
    void cannotPublishCouponWithEmptyUsageLimit() {
        scenario
                .when().publishCoupon()
                    .withCouponCode("INVALID-OPTIONAL")
                    .withDiscountRate("0.15")
                    .withUsageLimit(EMPTY_STRING)
                .then().shouldFail()
                    .errorMessage("The request contains one or more validation errors")
                    .fieldErrorMessage("usageLimit", "Usage limit must be an integer");
    }

    @Tag("UC-004.5")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void customerShouldNotBeAbleToPublishCoupon() {
        scenario
                .given().loggedInAsCustomer()
                .when().publishCoupon()
                .then().shouldFail()
                    .errorMessage(PERMISSION_DENIED);
    }
}

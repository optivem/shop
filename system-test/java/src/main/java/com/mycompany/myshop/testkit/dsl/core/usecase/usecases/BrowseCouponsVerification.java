package com.mycompany.myshop.testkit.dsl.core.usecase.usecases;

import com.mycompany.myshop.testkit.dsl.core.shared.ResponseVerification;
import com.mycompany.myshop.testkit.dsl.core.shared.UseCaseContext;
import com.mycompany.myshop.testkit.common.Converter;
import com.mycompany.myshop.testkit.driver.port.dtos.BrowseCouponsResponse;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class BrowseCouponsVerification extends ResponseVerification<BrowseCouponsResponse> {
    public BrowseCouponsVerification(BrowseCouponsResponse response, UseCaseContext context) {
        super(response, context);
    }

    public BrowseCouponsVerification hasCouponWithCode(String couponCodeAlias) {
        findCouponByCode(couponCodeAlias);
        return this;
    }

    public BrowseCouponsVerification couponHasDiscountRate(String couponCodeAlias, BigDecimal expectedDiscountRate) {
        var coupon = findCouponByCode(couponCodeAlias);
        assertThat(coupon.getDiscountRate())
                .as("Discount rate for coupon '%s'", couponCodeAlias)
                .isEqualByComparingTo(expectedDiscountRate);
        return this;
    }

    public BrowseCouponsVerification couponHasDiscountRate(String couponCodeAlias, String expectedDiscountRate) {
        return couponHasDiscountRate(couponCodeAlias, Converter.toBigDecimal(expectedDiscountRate));
    }

    public BrowseCouponsVerification couponHasValidFrom(String couponCodeAlias, String expectedValidFrom) {
        var coupon = findCouponByCode(couponCodeAlias);
        var expectedInstant = Converter.toInstant(expectedValidFrom);
        assertThat(coupon.getValidFrom())
                .as("ValidFrom for coupon '%s'", couponCodeAlias)
                .isEqualTo(expectedInstant);
        return this;
    }

    public BrowseCouponsVerification couponHasValidTo(String couponCodeAlias, String expectedValidTo) {
        var coupon = findCouponByCode(couponCodeAlias);
        var expectedInstant = Converter.toInstant(expectedValidTo);
        assertThat(coupon.getValidTo())
                .as("ValidTo for coupon '%s'", couponCodeAlias)
                .isEqualTo(expectedInstant);
        return this;
    }

    public BrowseCouponsVerification couponHasUsageLimit(String couponCodeAlias, int expectedUsageLimit) {
        var coupon = findCouponByCode(couponCodeAlias);
        assertThat(coupon.getUsageLimit())
                .as("Usage limit for coupon '%s'", couponCodeAlias)
                .isEqualTo(expectedUsageLimit);
        return this;
    }

    public BrowseCouponsVerification couponHasNoValidFrom(String couponCodeAlias) {
        var coupon = findCouponByCode(couponCodeAlias);
        assertThat(coupon.getValidFrom())
                .as("ValidFrom for coupon '%s' (valid immediately)", couponCodeAlias)
                .isNull();
        return this;
    }

    public BrowseCouponsVerification couponHasNoValidTo(String couponCodeAlias) {
        var coupon = findCouponByCode(couponCodeAlias);
        assertThat(coupon.getValidTo())
                .as("ValidTo for coupon '%s' (never expires)", couponCodeAlias)
                .isNull();
        return this;
    }

    public BrowseCouponsVerification couponHasNoUsageLimit(String couponCodeAlias) {
        var coupon = findCouponByCode(couponCodeAlias);
        // The system stores "no usage limit" as Integer.MAX_VALUE, which the UI shows as "Unlimited".
        assertThat(coupon.getUsageLimit())
                .as("Usage limit for coupon '%s' (unlimited)", couponCodeAlias)
                .isIn(null, Integer.MAX_VALUE);
        return this;
    }

    public BrowseCouponsVerification couponHasUsedCount(String couponCode, int expectedUsedCount) {
        var coupon = findCouponByCode(couponCode);
        assertThat(coupon.getUsedCount())
                .as("Used count for coupon '%s'", couponCode)
                .isEqualTo(expectedUsedCount);
        return this;
    }

    public BrowseCouponsVerification couponHasStatus(String couponCodeAlias, String expectedStatus) {
        var coupon = findCouponByCode(couponCodeAlias);
        assertThat(coupon.getStatus())
                .as("Status for coupon '%s'", couponCodeAlias)
                .isEqualTo(expectedStatus);
        return this;
    }

    /** The listed coupons begin with these (aliases), in this order. */
    public BrowseCouponsVerification startsWithCoupons(List<String> couponCodeAliases) {
        assertThat(getResponse()).as("Response should not be null").isNotNull();
        assertThat(getResponse().getCoupons()).as("Coupons list should not be null").isNotNull();
        var expectedCodes = couponCodeAliases.stream().map(getContext()::getParamValue).toList();
        var listedCodes = getResponse().getCoupons().stream().map(BrowseCouponsResponse.CouponDto::getCode).toList();
        assertThat(listedCodes)
                .as("Coupons listed first, in order")
                .startsWith(expectedCodes.toArray(String[]::new));
        return this;
    }

    private BrowseCouponsResponse.CouponDto findCouponByCode(String couponCodeAlias) {
        assertThat(couponCodeAlias)
                .as("Coupon code alias parameter")
                .isNotNull();

        assertThat(getResponse())
                .as("Response should not be null")
                .isNotNull();
        assertThat(getResponse().getCoupons())
                .as("Coupons list should not be null")
                .isNotNull();

        var couponCode = getContext().getParamValue(couponCodeAlias);

        return getResponse().getCoupons().stream()
                .filter(c -> couponCode.equals(c.getCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        String.format("Coupon with code '%s' not found. Available coupons: %s",
                                couponCode,
                                getResponse().getCoupons().stream()
                                        .map(BrowseCouponsResponse.CouponDto::getCode)
                                        .toList())));
    }
}

package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.dsl.port.given.GivenStage;
import com.optivem.testing.Channel;
import com.optivem.testing.DataSource;
import com.optivem.testing.Isolated;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

/**
 * The coupon list, newest first. The coupons table is shared and never emptied, so these tests check that the
 * scenario's coupons come first, in order: true only while no other test publishes a coupon. Not covered: the total
 * of 3 and the empty page 3 of @UC-005.3, and @UC-005.7 (no coupon published), which need a coupon set of their own.
 */
@Isolated("checks that its coupons are the newest; a coupon published in parallel would come before them")
class BrowseCouponsPositiveIsolatedTest extends BaseAcceptanceTest {
    private GivenStage givenThreeCouponsPublishedInOrder() {
        return scenario
                .given().coupon()
                    .withCouponCode("SUMMER2025")
                    .withDiscountRate("0.15")
                    .withValidFrom("2025-06-01T00:00:00Z")
                    .withValidTo("2025-08-31T23:59:59Z")
                    .withUsageLimit("100")
                .and().coupon()
                    .withCouponCode("SAVE10")
                    .withDiscountRate("0.10")
                .and().coupon()
                    .withCouponCode("LIMITED2026")
                    .withDiscountRate("0.20")
                    .withValidFrom("2026-01-01T00:00:00Z")
                    .withUsageLimit("2")
                .and().loggedInAsAdmin();
    }

    @Tag("UC-005.1")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldListEveryCouponNewestFirst() {
        givenThreeCouponsPublishedInOrder()
                .when().browseCoupons()
                .then().shouldSucceed()
                    .couponList()
                        .startsWithCoupons("LIMITED2026", "SAVE10", "SUMMER2025");
    }

    // Page 2 also holds the coupons published before the scenario, after SUMMER2025.
    @Tag("UC-005.3")
    @TestTemplate
    @Channel(ChannelType.API)
    @DataSource({"1", "LIMITED2026,SAVE10"})
    @DataSource({"2", "SUMMER2025"})
    void shouldReadTheCouponsOnePageAtATime(String page, String coupons) {
        givenThreeCouponsPublishedInOrder()
                .when().browseCoupons()
                    .withPage(page)
                    .withSize("2")
                .then().shouldSucceed()
                    .couponList()
                        .startsWithCoupons(coupons.split(","));
    }

    // The UI reads the coupon back from the coupon list, newest first with no paging: coupons published in parallel
    // would push it off the page.
    @Tag("UC-005.4")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowHowManyTimesACouponHasBeenUsed() {
        scenario
                .given().coupon()
                    .withCouponCode("LIMITED2026")
                    .withUsageLimit("2")
                .and().order()
                    .withOrderNumber("ORD-1")
                    .withCouponCode("LIMITED2026")
                .and().order()
                    .withOrderNumber("ORD-2")
                    .withCouponCode("LIMITED2026")
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("LIMITED2026")
                    .hasUsedCount(2);
    }

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowACurrentCouponAsActive() {
        scenario
                .given().coupon()
                    .withCouponCode("SAVE10")
                    .withDiscountRate("0.10")
                .and().loggedInAsAdmin()
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("SAVE10")
                    .hasStatus("Active");
    }

    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowACouponNotYetValidAsNotYetValid() {
        scenario
                .given().coupon()
                    .withCouponCode("FUTURE2099")
                    .withDiscountRate("0.10")
                    .withValidFrom("2099-01-01T00:00:00Z")
                .and().loggedInAsAdmin()
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("FUTURE2099")
                    .hasStatus("Not Yet Valid");
    }

    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowAPastCouponAsExpired() {
        scenario
                .given().coupon()
                    .withCouponCode("PAST2000")
                    .withDiscountRate("0.10")
                    .withValidFrom("2000-01-01T00:00:00Z")
                    .withValidTo("2000-12-31T23:59:59Z")
                .and().loggedInAsAdmin()
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("PAST2000")
                    .hasStatus("Expired");
    }

    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowACouponAtItsUsageLimitAsLimitReached() {
        scenario
                .given().coupon()
                    .withCouponCode("ONCE")
                    .withDiscountRate("0.10")
                    .withUsageLimit("1")
                .and().order()
                    .withOrderNumber("ORD-1")
                    .withCouponCode("ONCE")
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("ONCE")
                    .hasStatus("Limit Reached");
    }

    // The status follows the shop's Clock, not the browser's time: the Clock is staged inside a validity window that
    // is long past (and, in the second test, still ahead) for the machine running the browser.
    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowACouponAsActiveWhenTheClockIsInsideItsPastValidity() {
        scenario
                .given().clock()
                    .withTime("2000-06-15T12:00:00Z")
                .and().coupon()
                    .withCouponCode("CLOCKPAST")
                    .withDiscountRate("0.10")
                    .withValidFrom("2000-01-01T00:00:00Z")
                    .withValidTo("2000-12-31T23:59:59Z")
                .and().loggedInAsAdmin()
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("CLOCKPAST")
                    .hasStatus("Active");
    }

    @Tag("UC-005.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldShowACouponAsExpiredWhenTheClockIsAfterItsFutureValidity() {
        scenario
                .given().clock()
                    .withTime("2100-01-01T00:00:00Z")
                .and().coupon()
                    .withCouponCode("CLOCKFUTURE")
                    .withDiscountRate("0.10")
                    .withValidFrom("2099-01-01T00:00:00Z")
                    .withValidTo("2099-12-31T23:59:59Z")
                .and().loggedInAsAdmin()
                .when().browseCoupons()
                .then().shouldSucceed()
                .and().coupon("CLOCKFUTURE")
                    .hasStatus("Expired");
    }
}

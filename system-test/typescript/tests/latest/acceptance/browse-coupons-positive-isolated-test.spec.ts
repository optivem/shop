import { test, forChannels, ChannelType } from './base/fixtures.js';
import type { ScenarioDsl } from '../../../src/testkit/dsl/scenario-dsl.js';
import { criteria } from '../../commons/criteria.js';

// The coupon list, newest first. The coupons table is shared and never emptied, so these tests check that the
// scenario's coupons come first, in order: true only while no other test publishes a coupon. Not covered: the total
// of 3 and the empty page 3 of UC-005.3, and UC-005.7 (no coupon published), which need a coupon set of their own.
function givenThreeCouponsPublishedInOrder(scenario: ScenarioDsl) {
    return scenario
        .given()
        .coupon()
        .withCouponCode('SUMMER2025')
        .withDiscountRate('0.15')
        .withValidFrom('2025-06-01T00:00:00Z')
        .withValidTo('2025-08-31T23:59:59Z')
        .withUsageLimit("100")
        .and()
        .coupon()
        .withCouponCode('SAVE10')
        .withDiscountRate('0.10')
        .and()
        .coupon()
        .withCouponCode('LIMITED2026')
        .withDiscountRate('0.20')
        .withValidFrom('2026-01-01T00:00:00Z')
        .withUsageLimit("2")
        .and()
        .loggedInAsAdmin();
}

// Page 2 also holds the coupons published before the scenario, after SUMMER2025.
const pageCases = [
    { page: '1', coupons: ['LIMITED2026', 'SAVE10'] },
    { page: '2', coupons: ['SUMMER2025'] },
];

// Checks that its coupons are the newest; a coupon published in parallel would come before them.
test.describe('@isolated', () => {
    test.describe.configure({ mode: 'serial' });

    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldListEveryCouponNewestFirst', criteria('UC-005.1'), async ({ scenario }) => {
            await givenThreeCouponsPublishedInOrder(scenario)
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .couponList()
                .startsWithCoupons('LIMITED2026', 'SAVE10', 'SUMMER2025');
        });
    });

    forChannels(ChannelType.API)(() => {
        test.each(pageCases)('shouldReadTheCouponsOnePageAtATime_$page', criteria('UC-005.3'), async ({ scenario, page, coupons }) => {
            await givenThreeCouponsPublishedInOrder(scenario)
                .when()
                .browseCoupons()
                .withPage(page)
                .withSize('2')
                .then()
                .shouldSucceed()
                .couponList()
                .startsWithCoupons(...coupons);
        });
    });

    // The UI reads the coupon back from the coupon list, newest first with no paging: coupons published in parallel
    // would push it off the page.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowHowManyTimesACouponHasBeenUsed', criteria('UC-005.4'), async ({ scenario }) => {
            await scenario
                .given()
                .coupon()
                .withCouponCode('LIMITED2026')
                .withUsageLimit("2")
                .and()
                .order()
                .withOrderNumber('ORD-1')
                .withCouponCode('LIMITED2026')
                .and()
                .order()
                .withOrderNumber('ORD-2')
                .withCouponCode('LIMITED2026')
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('LIMITED2026')
                .hasUsedCount(2);
        });
    });
    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowACurrentCouponAsActive', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .coupon()
                .withCouponCode('SAVE10')
                .withDiscountRate('0.10')
                .and()
                .loggedInAsAdmin()
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('SAVE10')
                .hasStatus('Active');
        });
    });

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowACouponNotYetValidAsNotYetValid', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .coupon()
                .withCouponCode('FUTURE2099')
                .withDiscountRate('0.10')
                .withValidFrom('2099-01-01T00:00:00Z')
                .and()
                .loggedInAsAdmin()
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('FUTURE2099')
                .hasStatus('Not Yet Valid');
        });
    });

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowAPastCouponAsExpired', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .coupon()
                .withCouponCode('PAST2000')
                .withDiscountRate('0.10')
                .withValidFrom('2000-01-01T00:00:00Z')
                .withValidTo('2000-12-31T23:59:59Z')
                .and()
                .loggedInAsAdmin()
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('PAST2000')
                .hasStatus('Expired');
        });
    });

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowACouponAtItsUsageLimitAsLimitReached', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .coupon()
                .withCouponCode('ONCE')
                .withDiscountRate('0.10')
                .withUsageLimit('1')
                .and()
                .order()
                .withOrderNumber('ORD-1')
                .withCouponCode('ONCE')
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('ONCE')
                .hasStatus('Limit Reached');
        });
    });

    // The status follows the shop's Clock, not the browser's time: the Clock is staged inside a validity window that
    // is long past (and, in the second test, still ahead) for the machine running the browser.
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowACouponAsActiveWhenTheClockIsInsideItsPastValidity', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .clock()
                .withTime('2000-06-15T12:00:00Z')
                .and()
                .coupon()
                .withCouponCode('CLOCKPAST')
                .withDiscountRate('0.10')
                .withValidFrom('2000-01-01T00:00:00Z')
                .withValidTo('2000-12-31T23:59:59Z')
                .and()
                .loggedInAsAdmin()
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('CLOCKPAST')
                .hasStatus('Active');
        });
    });

    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldShowACouponAsExpiredWhenTheClockIsAfterItsFutureValidity', criteria('UC-005.2'), async ({ scenario }) => {
            await scenario
                .given()
                .clock()
                .withTime('2100-01-01T00:00:00Z')
                .and()
                .coupon()
                .withCouponCode('CLOCKFUTURE')
                .withDiscountRate('0.10')
                .withValidFrom('2099-01-01T00:00:00Z')
                .withValidTo('2099-12-31T23:59:59Z')
                .and()
                .loggedInAsAdmin()
                .when()
                .browseCoupons()
                .then()
                .shouldSucceed()
                .and()
                .coupon('CLOCKFUTURE')
                .hasStatus('Expired');
        });
    });
});

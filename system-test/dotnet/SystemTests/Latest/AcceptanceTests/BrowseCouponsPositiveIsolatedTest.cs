using Dsl.Core.UseCase;
using Dsl.Port.Given;
using Optivem.Testing;
using SystemTests.Latest.AcceptanceTests.Base;
using Xunit;

namespace SystemTests.Latest.AcceptanceTests;

/// <summary>
/// The coupon list, newest first. The coupons table is shared and never emptied, so these tests check that the
/// scenario's coupons come first, in order: true only while no other test publishes a coupon. Not covered: the total
/// of 3 and the empty page 3 of UC-005.3, and UC-005.7 (no coupon published), which need a coupon set of their own.
/// </summary>
[Collection("Isolated")]
[Trait("Category", "isolated")]
public class BrowseCouponsPositiveIsolatedTest : BaseAcceptanceTest
{
    private const string NewestReason = "checks that its coupons are the newest; a coupon published in parallel would come before them";
    private const string CouponListReason = "the UI reads the coupon back from the coupon list, newest first with no paging; coupons published in parallel would push it off the page";

    private IGivenStage GivenThreeCouponsPublishedInOrder(Channel channel)
        => Scenario(channel)
            .Given().Coupon().WithCouponCode("SUMMER2025").WithDiscountRate("0.15")
                .WithValidFrom("2025-06-01T00:00:00Z").WithValidTo("2025-08-31T23:59:59Z").WithUsageLimit("100")
            .And().Coupon().WithCouponCode("SAVE10").WithDiscountRate("0.10")
            .And().Coupon().WithCouponCode("LIMITED2026").WithDiscountRate("0.20")
                .WithValidFrom("2026-01-01T00:00:00Z").WithUsageLimit("2")
            .And().LoggedInAsAdmin();

    [Theory]
    [Isolated(NewestReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.1")]
    public async Task ShouldListEveryCouponNewestFirst(Channel channel)
    {
        await GivenThreeCouponsPublishedInOrder(channel)
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .CouponList().StartsWithCoupons("LIMITED2026", "SAVE10", "SUMMER2025");
    }

    // Page 2 also holds the coupons published before the scenario, after SUMMER2025.
    [Theory]
    [Isolated(NewestReason)]
    [ChannelData(ChannelType.API)]
    [ChannelInlineData("1", "LIMITED2026,SAVE10")]
    [ChannelInlineData("2", "SUMMER2025")]
    [Trait("tag", "UC-005.3")]
    public async Task ShouldReadTheCouponsOnePageAtATime(Channel channel, string page, string coupons)
    {
        await GivenThreeCouponsPublishedInOrder(channel)
            .When().BrowseCoupons().WithPage(page).WithSize("2")
            .Then().ShouldSucceed()
            .CouponList().StartsWithCoupons(coupons.Split(','));
    }

    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.4")]
    public async Task ShouldShowHowManyTimesACouponHasBeenUsed(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("LIMITED2026").WithUsageLimit("2")
            .And().Order().WithOrderNumber("ORD-1").WithCouponCode("LIMITED2026")
            .And().Order().WithOrderNumber("ORD-2").WithCouponCode("LIMITED2026")
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("LIMITED2026")
            .HasUsedCount(2);
    }

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowACurrentCouponAsActive(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("SAVE10").WithDiscountRate("0.10")
            .And().LoggedInAsAdmin()
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("SAVE10")
            .HasStatus("Active");
    }

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowACouponNotYetValidAsNotYetValid(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("FUTURE2099").WithDiscountRate("0.10").WithValidFrom("2099-01-01T00:00:00Z")
            .And().LoggedInAsAdmin()
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("FUTURE2099")
            .HasStatus("Not Yet Valid");
    }

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowAPastCouponAsExpired(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("PAST2000").WithDiscountRate("0.10")
                .WithValidFrom("2000-01-01T00:00:00Z").WithValidTo("2000-12-31T23:59:59Z")
            .And().LoggedInAsAdmin()
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("PAST2000")
            .HasStatus("Expired");
    }

    // The status is worked out against the Clock's time, by the API and by the coupon table alike.
    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowACouponAtItsUsageLimitAsLimitReached(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("ONCE").WithDiscountRate("0.10").WithUsageLimit("1")
            .And().Order().WithOrderNumber("ORD-1").WithCouponCode("ONCE")
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("ONCE")
            .HasStatus("Limit Reached");
    }

    // The status follows the shop's Clock, not the browser's time: the Clock is staged inside a validity window that
    // is long past (and, in the second test, still ahead) for the machine running the browser.
    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowACouponAsActiveWhenTheClockIsInsideItsPastValidity(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2000-06-15T12:00:00Z")
            .And().Coupon().WithCouponCode("CLOCKPAST").WithDiscountRate("0.10")
                .WithValidFrom("2000-01-01T00:00:00Z").WithValidTo("2000-12-31T23:59:59Z")
            .And().LoggedInAsAdmin()
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("CLOCKPAST")
            .HasStatus("Active");
    }

    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-005.2")]
    public async Task ShouldShowACouponAsExpiredWhenTheClockIsAfterItsFutureValidity(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2100-01-01T00:00:00Z")
            .And().Coupon().WithCouponCode("CLOCKFUTURE").WithDiscountRate("0.10")
                .WithValidFrom("2099-01-01T00:00:00Z").WithValidTo("2099-12-31T23:59:59Z")
            .And().LoggedInAsAdmin()
            .When().BrowseCoupons()
            .Then().ShouldSucceed()
            .And().Coupon("CLOCKFUTURE")
            .HasStatus("Expired");
    }
}

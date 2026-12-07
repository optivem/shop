using SystemTests.Latest.AcceptanceTests.Base;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

[Collection("Isolated")]
[Trait("Category", "isolated")]
public class PlaceOrderPositiveIsolatedTest : BaseAcceptanceTest
{
    private const string ClockReason = "mutates the shared wall clock to year-end and coupon-validity times; parallel runs would clash on the clock";
    private const string CouponListReason = "the UI reads the coupon back from the coupon list, newest first with no paging; coupons published in parallel would push it off the page";

    [Theory]
    [Isolated(CouponListReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.5")]
    [Trait("tag", "UC-005.4")]
    public async Task CouponUsageCountHasBeenIncrementedAfterItsBeenUsed(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("SUMMER2025")
            .When().PlaceOrder().WithCouponCode("SUMMER2025")
            .Then().ShouldSucceed()
            .And().Coupon("SUMMER2025")
            .HasUsedCount(1);
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.6")]
    public async Task ShouldRecordPlacementTimestamp(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2026-01-15T10:30:00Z")
            .When().PlaceOrder()
            .Then().ShouldSucceed()
            .And().Clock()
            .HasTime("2026-01-15T10:30:00Z");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.7")]
    public async Task ShouldApplyFullPriceWithoutPromotion(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice("20.00")
            .And().Promotion().WithActive(false)
            .And().Country().WithTaxRate("0.00")
            .When().PlaceOrder().WithQuantity("5")
            .Then().ShouldSucceed()
            .And().Order()
            .HasTotalPrice("100.00");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.7")]
    public async Task ShouldApplyDiscountWhenPromotionIsActive(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice("20.00")
            .And().Promotion().WithActive(true).WithDiscount("0.5")
            .And().Country().WithTaxRate("0.00")
            .When().PlaceOrder().WithQuantity("5")
            .Then().ShouldSucceed()
            .And().Order()
            .HasTotalPrice("50.00");
    }

    [Theory]
    [Isolated(ClockReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.13")]
    public async Task ShouldPlaceOrderOneSecondBeforeYearEndClosing(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2026-12-31T23:58:59Z")
            .When().PlaceOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [Isolated(ClockReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.13")]
    public async Task ShouldPlaceOrderWhenYearEndClosingIsOver(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2027-01-01T00:00:00Z")
            .When().PlaceOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [Isolated(ClockReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.11")]
    public async Task ShouldPlaceOrderWithCouponOnFirstSecondOfItsValidity(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2023-06-01T00:00:00Z")
            .And().Coupon().WithCouponCode("VALIDFROM2023").WithValidFrom("2023-06-01T00:00:00Z").WithValidTo("2023-08-31T23:59:59Z")
            .When().PlaceOrder().WithCouponCode("VALIDFROM2023")
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon("VALIDFROM2023");
    }

    [Theory]
    [Isolated(ClockReason)]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.11")]
    public async Task ShouldPlaceOrderWithCouponOnLastSecondOfItsValidity(Channel channel)
    {
        await Scenario(channel)
            .Given().Clock().WithTime("2023-08-31T23:59:59Z")
            .And().Coupon().WithCouponCode("VALIDTO2023").WithValidFrom("2023-06-01T00:00:00Z").WithValidTo("2023-08-31T23:59:59Z")
            .When().PlaceOrder().WithCouponCode("VALIDTO2023")
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon("VALIDTO2023");
    }
}

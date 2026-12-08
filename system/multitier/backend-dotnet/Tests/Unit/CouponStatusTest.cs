using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Services;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>The status the coupon list gives each coupon, worked out against the Clock's time.</summary>
public class CouponStatusTests
{
    private static readonly DateTime Now = new(2025, 6, 15, 12, 0, 0, DateTimeKind.Utc);

    private static Coupon Coupon(DateTime? validFrom, DateTime? validTo, int? usageLimit, int usedCount) => new()
    {
        Code = "SAVE10",
        DiscountRate = 0.10m,
        ValidFrom = validFrom,
        ValidTo = validTo,
        UsageLimit = usageLimit,
        UsedCount = usedCount,
    };

    [Fact]
    public void ACouponWithNoLimitsIsActive() =>
        Assert.Equal("Active", CouponService.StatusOf(Coupon(null, null, null, 0), Now));

    [Fact]
    public void ACouponBeforeItsValidFromTimeIsNotYetValid() =>
        Assert.Equal("Not Yet Valid", CouponService.StatusOf(Coupon(Now.AddDays(1), null, null, 0), Now));

    [Fact]
    public void ACouponAfterItsValidToTimeIsExpired() =>
        Assert.Equal("Expired", CouponService.StatusOf(Coupon(null, Now.AddDays(-1), null, 0), Now));

    [Fact]
    public void ACouponAtItsUsageLimitIsLimitReached() =>
        Assert.Equal("Limit Reached", CouponService.StatusOf(Coupon(null, null, 2, 2), Now));

    [Fact]
    public void ACouponBelowItsUsageLimitIsActive() =>
        Assert.Equal("Active", CouponService.StatusOf(Coupon(null, null, 2, 1), Now));

    [Fact]
    public void ExpiryComesBeforeTheUsageLimit() =>
        Assert.Equal("Expired", CouponService.StatusOf(Coupon(null, Now.AddDays(-1), 1, 1), Now));
}

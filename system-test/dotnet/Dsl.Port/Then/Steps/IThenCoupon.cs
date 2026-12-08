using System.Runtime.CompilerServices;

namespace Dsl.Port.Then.Steps;

public interface IThenCoupon
{
    IThenCoupon HasDiscountRate(string discountRate);

    IThenCoupon IsValidFrom(string validFrom);

    IThenCoupon IsValidTo(string validTo);

    IThenCoupon HasUsageLimit(int usageLimit);

    /// <summary>The coupon has no valid-from time, so it is valid immediately.</summary>
    IThenCoupon IsValidImmediately();

    /// <summary>The coupon has no valid-to time, so it never expires.</summary>
    IThenCoupon NeverExpires();

    /// <summary>The coupon has no usage limit.</summary>
    IThenCoupon HasUnlimitedUsage();

    IThenCoupon HasUsedCount(int expectedUsedCount);

    /// <summary>The status the UI shows: Active, Not Yet Valid, Expired or Limit Reached. The API reports none, so check it on the UI only.</summary>
    IThenCoupon HasStatus(string expectedStatus);

    TaskAwaiter GetAwaiter();
}

using Driver.Port.Dtos;
using Common.Domain;

namespace Dsl.Core.Scenario;

/// <summary>
/// Default values for scenario test builders.
/// These defaults are used when test data is not explicitly specified.
/// </summary>
public static class ScenarioDefaults
{
    // Product defaults
    public const string DefaultSku = "DEFAULT-SKU";
    public const string DefaultUnitPrice = "20.00";

    // Order defaults
    public const string DefaultOrderNumber = "DEFAULT-ORDER";
    public const string DefaultQuantity = "1";
    public const string DefaultTrackingNumber = "DEFAULT-TRACKING";
    public const string DefaultCountry = "US";
    public const OrderStatus DefaultOrderStatus = OrderStatus.Placed;

    // Promotion defaults
    public const bool DefaultPromotionActive = false;
    public const string DefaultPromotionDiscount = "1.00";

    // Clock defaults
    /// <summary>The time the clock gives a scenario that doesn't set it (a given clock without a time is DefaultTime).</summary>
    public const string DefaultNow = "2024-01-15T10:30:00Z";
    public const string DefaultTime = "2025-12-24T10:00:00Z";
    public const string WeekdayTime = "2026-01-15T10:30:00Z";
    public const string WeekendTime = "2026-01-17T10:30:00Z";

    // Tax defaults
    public const string DefaultTaxRate = "0.07";

    // Coupon defaults
    public const string DefaultCouponCode = "DEFAULT-COUPON";
    public const string DefaultDiscountRate = "0.10";
    public const string DefaultValidFrom = "2024-01-01T00:00:00Z";
    public const string DefaultValidTo = "2024-12-31T23:59:59Z";
    public const string DefaultUsageLimit = "1000";

    // Profile / shipping address defaults (the shipping address country defaults to DefaultCountry)
    public const string DefaultFirstName = "Ana";
    public const string DefaultLastName = "Novak";
    public const string DefaultStreet = "Main St 1";
    public const string DefaultPostalCode = "10115";
    public const string DefaultCity = "Berlin";
    public const string DefaultProfileCountry = "DE";
    /// <summary>The shipping country a visitor chooses when signing up (UC-013).</summary>
    public const string DefaultSignUpCountry = "GB";

    /// <summary>Leaves the field out of the request: null is omitted from the JSON.</summary>
    public const string? Empty = null;

    /// <summary>Sends the field as an empty string ("") on the wire, so a typed field can be shown to reject it.</summary>
    public const string EmptyString = "";
}




using static SystemTests.Commons.Constants.ErrorMessages;
using static Dsl.Core.Scenario.ScenarioDefaults;
using SystemTests.Latest.AcceptanceTests.Base;
using SystemTests.Commons.Providers;
using Dsl.Core.UseCase;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class PublishCouponNegativeTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("0.0")]
    [ChannelInlineData("-0.01")]
    [ChannelInlineData("-0.15")]
    [Trait("tag", "UC-004.7")]
    public async Task CannotPublishCouponWithZeroOrNegativeDiscount(Channel channel, string discountRate)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-COUPON")
                .WithDiscountRate(discountRate)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("discountRate", "Discount rate must be greater than 0.00");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("1.01")]
    [ChannelInlineData("2.00")]
    [Trait("tag", "UC-004.7")]
    public async Task CannotPublishCouponWithDiscountGreaterThan100Percent(Channel channel, string discountRate)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-COUPON")
                .WithDiscountRate(discountRate)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("discountRate", "Discount rate must be at most 1.00");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("0")]
    [ChannelInlineData("-1")]
    [ChannelInlineData("-100")]
    [Trait("tag", "UC-004.8")]
    public async Task CannotPublishCouponWithZeroOrNegativeUsageLimit(Channel channel, string usageLimit)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-LIMIT")
                .WithDiscountRate("0.15")
                .WithUsageLimit(usageLimit)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("usageLimit", "Usage limit must be positive");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [ChannelClassData(typeof(EmptyArgumentsProvider))]
    [Trait("tag", "UC-004.6")]
    public async Task ShouldRejectCouponWithBlankCode(Channel channel, string code)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode(code)
                .WithDiscountRate("0.10")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("code", "Coupon code must not be blank");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.10")]
    public async Task CannotPublishCouponWithEmptyValidFrom(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-OPTIONAL")
                .WithDiscountRate("0.15")
                .WithValidFrom(EmptyString)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("validFrom", "Valid from must be a valid date-time");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.10")]
    public async Task CannotPublishCouponWithEmptyValidTo(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-OPTIONAL")
                .WithDiscountRate("0.15")
                .WithValidTo(EmptyString)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("validTo", "Valid to must be a valid date-time");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.10")]
    public async Task CannotPublishCouponWithUnparseableValidFrom(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-OPTIONAL")
                .WithDiscountRate("0.15")
                .WithValidFrom("abc")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("validFrom", "Valid from must be a valid date-time");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.10")]
    public async Task CannotPublishCouponWithUnparseableValidTo(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-OPTIONAL")
                .WithDiscountRate("0.15")
                .WithValidTo("abc")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("validTo", "Valid to must be a valid date-time");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.11")]
    public async Task CannotPublishCouponWithValidToBeforeValidFrom(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-PERIOD")
                .WithDiscountRate("0.15")
                .WithValidFrom("2025-08-31T23:59:59Z")
                .WithValidTo("2025-06-01T00:00:00Z")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("validTo", "Valid to must not be before valid from");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-004.10")]
    public async Task CannotPublishCouponWithEmptyUsageLimit(Channel channel)
    {
        await Scenario(channel)
            .When().PublishCoupon()
                .WithCouponCode("INVALID-OPTIONAL")
                .WithDiscountRate("0.15")
                .WithUsageLimit(EmptyString)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("usageLimit", "Usage limit must be an integer");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-004.5")]
    public async Task CustomerShouldNotBeAbleToPublishCoupon(Channel channel)
    {
        await Scenario(channel)
            .Given().LoggedInAsCustomer()
            .When().PublishCoupon()
            .Then().ShouldFail()
            .ErrorMessage(PermissionDenied);
    }
}

using static SystemTests.Commons.Constants.ErrorMessages;
using SystemTests.Commons.Providers;
using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Optivem.Testing;
using Dsl.Port.When.Steps;

namespace SystemTests.Latest.AcceptanceTests;

public class PlaceOrderNegativeTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithInvalidQuantity(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity("invalid-quantity")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must be an integer");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.9")]
    public async Task ShouldRejectOrderWithNonExistentSku(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithSku("NON-EXISTENT-SKU-12345")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("sku", "Product does not exist for SKU: NON-EXISTENT-SKU-12345");
    }

    // Stock: an order above the available quantity is rejected with the number of units in stock.
    [Theory(Skip = "optivem/shop#432 / #433")]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.19")]
    [Trait("tag", "narrative-5c")]
    public async Task ShouldRejectAnOrderAboveTheStock(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithSku("DELL-XPS").WithAvailableQuantity(2)
            .When().PlaceOrder().WithSku("DELL-XPS").WithQuantity("3")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Only 2 units are in stock");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithNegativeQuantity(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity("-10")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must be positive");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithZeroQuantity(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity("0")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must be positive");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelClassData(typeof(EmptyArgumentsProvider))]
    [Trait("tag", "UC-001.9")]
    public async Task ShouldRejectOrderWithEmptySku(Channel channel, string sku)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithSku(sku)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("sku", "SKU must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelClassData(typeof(EmptyArgumentsProvider))]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithEmptyQuantity(Channel channel, string emptyQuantity)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity(emptyQuantity)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("3.5")]
    [ChannelInlineData("lala")]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithNonIntegerQuantity(Channel channel, string nonIntegerQuantity)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity(nonIntegerQuantity)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must be an integer");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelClassData(typeof(EmptyArgumentsProvider))]
    [Trait("tag", "UC-001.16")]
    public async Task ShouldRejectOrderWithEmptyCountry(Channel channel, string emptyCountry)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithCountry(emptyCountry)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("country", "Country must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.16")]
    public async Task ShouldRejectOrderWithInvalidCountry(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithCountry("XX")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("country", "Country does not exist: XX");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.8")]
    public async Task ShouldRejectOrderWithNullQuantity(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithQuantity(null)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("quantity", "Quantity must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.9")]
    public async Task ShouldRejectOrderWithNullSku(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithSku(null)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("sku", "SKU must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.16")]
    public async Task ShouldRejectOrderWithNullCountry(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithCountry(null)
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("country", "Country must not be empty");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.11")]
    public async Task CannotPlaceOrderWithNonExistentCoupon(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithCouponCode("INVALIDCOUPON")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("couponCode", "Coupon code INVALIDCOUPON does not exist")
            .NoOrderPersisted();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.11")]
    public async Task CannotPlaceOrderWithCouponThatHasExceededUsageLimit(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("LIMITED2024").WithUsageLimit("2")
            .And().Order().WithOrderNumber("ORD-1").WithCouponCode("LIMITED2024")
            .And().Order().WithOrderNumber("ORD-2").WithCouponCode("LIMITED2024")
            .When().PlaceOrder().WithOrderNumber("ORD-3").WithCouponCode("LIMITED2024")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("couponCode", "Coupon code LIMITED2024 has exceeded its usage limit");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.12")]
    public async Task AdminShouldNotBeAbleToPlaceOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().LoggedInAsAdmin()
            .When().PlaceOrder()
            .Then().ShouldFail()
            .ErrorMessage(PermissionDenied);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.18")]
    public async Task AnonymousShouldNotBeAbleToPlaceOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().NotLoggedIn()
            .When().PlaceOrder()
            .Then().ShouldFail()
            .ErrorMessage(AuthenticationRequired);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    public async Task ShouldRejectReusingAnIdempotencyKeyForADifferentOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithIdempotencyKey("ORDER-KEY").WithQuantity("1")
            .And().LoggedInAsCustomer()
            .When().PlaceOrder().WithOrderNumber("SECOND-ORDER").WithIdempotencyKey("ORDER-KEY").WithQuantity("2")
            .Then().ShouldFail()
            .ErrorMessage("Idempotency-Key has already been used with a different request");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [ChannelInlineData("firstName", "First name is required")]
    [ChannelInlineData("lastName", "Last name is required")]
    [ChannelInlineData("street", "Street is required")]
    [ChannelInlineData("postalCode", "Postal code is required")]
    [ChannelInlineData("city", "City is required")]
    [ChannelInlineData("country", "Country is required")]
    [Trait("tag", "UC-001.10")]
    public async Task ShouldRejectOrderWithIncompleteShippingAddress(Channel channel, string field, string message)
    {
        await WithShippingField(Scenario(channel).When().PlaceOrder(), field, "")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage($"shippingAddress.{field}", message);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.10")]
    public async Task ShouldRejectOrderWithShippingAddressFieldOfOnlySpaces(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithShippingCity("   ")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("shippingAddress.city", "City is required");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.10")]
    public async Task ShouldRejectOrderShippedToUnsupportedCountry(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithShippingCountry("XX")
            .Then().ShouldFail()
            .ErrorMessage("The request contains one or more validation errors")
            .FieldErrorMessage("shippingAddress.country", "Country does not exist: XX");
    }

    private static IWhenPlaceOrder WithShippingField(IWhenPlaceOrder placeOrder, string field, string value) => field switch
    {
        "firstName" => placeOrder.WithShippingFirstName(value),
        "lastName" => placeOrder.WithShippingLastName(value),
        "street" => placeOrder.WithShippingStreet(value),
        "postalCode" => placeOrder.WithShippingPostalCode(value),
        "city" => placeOrder.WithShippingCity(value),
        "country" => placeOrder.WithShippingCountry(value),
        _ => throw new ArgumentOutOfRangeException(nameof(field), field, "Not a shipping address field")
    };
}

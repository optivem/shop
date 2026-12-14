using static Dsl.Core.Scenario.ScenarioDefaults;
using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Driver.Port.Dtos;
using Common.Domain;
using Dsl.Port.Then.Steps;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class PlaceOrderPositiveTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.1")]
    public async Task ShouldBeAbleToPlaceOrderForValidInput(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithSku("BOOK-123").WithUnitPrice("20.00")
            .And().Country().WithCode("US").WithTaxRate("0.10")
            .When().PlaceOrder().WithSku("BOOK-123").WithQuantity("5").WithCountry("US")
            .Then().ShouldSucceed();
    }

    // Placing an order publishes an OrderPlaced event (docs/events/order-placed.md), read from the order-placed topic.
    [SkippableTheory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    public async Task PlacingAnOrderShouldPublishAnOrderPlacedEvent(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder()
            .Then().ShouldSucceed()
            .And().OrderPlacedEvent()
            .IsPublished();
    }

    // Stock: an order for exactly the available quantity is placed.
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.19")]
    public async Task ShouldPlaceAnOrderWithinTheStock(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithSku("DELL-XPS").WithAvailableQuantity(2)
            .When().PlaceOrder().WithSku("DELL-XPS").WithQuantity("2")
            .Then().ShouldSucceed();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.1")]
    public async Task OrderStatusShouldBePlacedAfterPlacingOrder(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(OrderStatus.Placed);
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.2")]
    public async Task ShouldCalculateBasePriceAsProductOfUnitPriceAndQuantity(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice("20.00")
            .When().PlaceOrder().WithQuantity("5")
            .Then().ShouldSucceed()
            .And().Order()
            .HasBasePrice("100.00");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("20.00", "5", "100.00")]
    [ChannelInlineData("10.00", "3", "30.00")]
    [ChannelInlineData("15.50", "4", "62.00")]
    [ChannelInlineData("99.99", "1", "99.99")]
    [Trait("tag", "UC-001.2")]
    public async Task ShouldPlaceOrderWithCorrectBasePriceParameterized(Channel channel, string unitPrice, string quantity, string basePrice)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice(unitPrice)
            .When().PlaceOrder().WithQuantity(quantity)
            .Then().ShouldSucceed()
            .And().Order()
            .HasBasePrice(basePrice);
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.1")]
    public async Task OrderPrefixShouldBeORD(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasOrderNumberPrefix("ORD-");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    public async Task DiscountRateShouldBeAppliedForCoupon(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("SUMMER2025").WithDiscountRate("0.15")
            .When().PlaceOrder().WithCouponCode("SUMMER2025")
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon("SUMMER2025")
            .HasDiscountRate("0.15");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    public async Task DiscountRateShouldBeNotAppliedWhenThereIsNoCoupon(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder().WithCouponCode(null)
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon(null!)
            .HasDiscountRate("0.00")
            .HasDiscountAmount("0.00");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    public async Task SubtotalPriceShouldBeCalculatedAsTheBasePriceMinusDiscountAmountWhenWeHaveCoupon(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithDiscountRate("0.15")
            .And().Product().WithUnitPrice("20.00")
            .When().PlaceOrder().WithCouponCode().WithQuantity("5")
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon()
            .HasDiscountRate("0.15")
            .HasBasePrice("100.00")
            .HasDiscountAmount("15.00")
            .HasSubtotalPrice("85.00");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    public async Task SubtotalPriceShouldBeSameAsBasePriceWhenNoCoupon(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice("20.00")
            .When().PlaceOrder().WithQuantity("5")
            .Then().ShouldSucceed()
            .And().Order()
            .HasBasePrice("100.00")
            .HasDiscountAmount("0.00")
            .HasSubtotalPrice("100.00");
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("UK", "0.09")]
    [ChannelInlineData("US", "0.20")]
    [Trait("tag", "UC-001.16")]
    public async Task CorrectTaxRateShouldBeUsedBasedOnCountry(Channel channel, string country, string taxRate)
    {
        await Scenario(channel)
            .Given().Country().WithCode(country).WithTaxRate(taxRate)
            .When().PlaceOrder().WithCountry(country)
            .Then().ShouldSucceed()
            .And().Order()
            .HasTaxRate(taxRate);
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData("UK", "0.09", "50.00", "4.50", "54.50")]
    [ChannelInlineData("US", "0.20", "100.00", "20.00", "120.00")]
    [Trait("tag", "UC-001.16")]
    public async Task TotalPriceShouldBeSubtotalPricePlusTaxAmount(Channel channel, string country, string taxRate, string subtotalPrice, string expectedTaxAmount, string expectedTotalPrice)
    {
        await Scenario(channel)
            .Given().Country().WithCode(country).WithTaxRate(taxRate)
            .And().Product().WithUnitPrice(subtotalPrice)
            .When().PlaceOrder().WithCountry(country).WithQuantity("1")
            .Then().ShouldSucceed()
            .And().Order()
            .HasTaxRate(taxRate)
            .HasSubtotalPrice(subtotalPrice)
            .HasTaxAmount(expectedTaxAmount)
            .HasTotalPrice(expectedTotalPrice);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.16")]
    public async Task OrderTotalShouldIncludeTax(Channel channel)
    {
        await Scenario(channel)
            .Given().Country().WithCode("DE").WithTaxRate("0.19")
            .When().PlaceOrder().WithCountry("DE")
            .Then().ShouldSucceed()
            .And().Order()
            .HasSubtotalPrice("20.00")
            .HasTaxRate("0.19")
            .HasTotalPrice("23.80");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    public async Task OrderTotalShouldReflectCouponDiscount(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("DISC10").WithDiscountRate("0.10")
            .When().PlaceOrder().WithCouponCode("DISC10")
            .Then().ShouldSucceed()
            .And().Order()
            .HasSubtotalPrice("18.00")
            .HasDiscountRate("0.10")
            .HasAppliedCoupon("DISC10")
            .HasTotalPrice("19.26");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.3")]
    [Trait("tag", "UC-001.16")]
    public async Task OrderTotalShouldApplyCouponDiscountAndTax(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("COMBO10").WithDiscountRate("0.10")
            .And().Country().WithCode("GB").WithTaxRate("0.20")
            .When().PlaceOrder().WithCountry("GB").WithCouponCode("COMBO10")
            .Then().ShouldSucceed()
            .And().Order()
            .HasSubtotalPrice("18.00")
            .HasDiscountRate("0.10")
            .HasTaxRate("0.20")
            .HasAppliedCoupon("COMBO10")
            .HasTotalPrice("21.60");
    }

    // Each amount is computed exactly and rounded once, half up, when stored: the total is rounded from the exact
    // subtotal plus tax (8.7125 + 1.7425 = 10.455 -> 10.46), not added up from the rounded 8.71 and 1.74.
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.17")]
    public async Task ShouldRoundEachAmountOnceHalfUp(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithUnitPrice("10.25")
            .And().Coupon().WithCouponCode("ROUND15").WithDiscountRate("0.15")
            .And().Country().WithCode("GB").WithTaxRate("0.20")
            .When().PlaceOrder().WithQuantity("1").WithCountry("GB").WithCouponCode("ROUND15")
            .Then().ShouldSucceed()
            .And().Order()
            .HasBasePrice("10.25")
            .HasDiscountAmount("1.54")
            .HasSubtotalPrice("8.71")
            .HasTaxAmount("1.74")
            .HasTotalPrice("10.46");
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-001.11")]
    public async Task ShouldPlaceOrderWithCouponOneUseUnderItsUsageLimit(Channel channel)
    {
        await Scenario(channel)
            .Given().Coupon().WithCouponCode("LIMITED2025").WithUsageLimit("2")
            .And().Order().WithOrderNumber("ORD-1").WithCouponCode("LIMITED2025")
            .When().PlaceOrder().WithOrderNumber("ORD-2").WithCouponCode("LIMITED2025")
            .Then().ShouldSucceed()
            .And().Order()
            .HasAppliedCoupon("LIMITED2025");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    public async Task ReplayingAnOrderWithTheSameIdempotencyKeyShouldReturnTheOriginalOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithIdempotencyKey("ORDER-KEY")
            .And().LoggedInAsCustomer()
            .When().PlaceOrder().WithOrderNumber("REPLAYED-ORDER").WithIdempotencyKey("ORDER-KEY")
            .Then().ShouldSucceed()
            .And().Order()
            .HasOrderNumber(DefaultOrderNumber);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    public async Task PlacingTheSameOrderTwiceWithoutAnIdempotencyKeyShouldCreateTwoOrders(Channel channel)
    {
        await Scenario(channel)
            .Given().Order()
            .And().LoggedInAsCustomer()
            .When().PlaceOrder().WithOrderNumber("SECOND-ORDER")
            .Then().ShouldSucceed()
            .And().Order()
            .DoesNotHaveOrderNumber(DefaultOrderNumber);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [ChannelInlineData("US", "0.00", "100.00", "0.00", "100.00")]
    [ChannelInlineData("DE", "0.19", "50.00", "9.50", "59.50")]
    [ChannelInlineData("GB", "0.20", "100.00", "20.00", "120.00")]
    [Trait("tag", "UC-001.4")]
    public async Task ShouldApplyTaxRateOfShippingAddressCountry(Channel channel, string country, string taxRate, string unitPrice, string taxAmount, string total)
    {
        await Scenario(channel)
            .Given().Country().WithCode(country).WithTaxRate(taxRate)
            .And().Product().WithUnitPrice(unitPrice)
            .When().PlaceOrder().WithQuantity("1").WithShippingCountry(country)
            .Then().ShouldSucceed()
            .And().Order()
            .HasTaxRate(taxRate)
            .HasTaxAmount(taxAmount)
            .HasTotalPrice(total)
            .HasCountry(country);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.15")]
    public async Task ShouldStoreShippingAddressWithOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Country().WithCode("DE")
            .When().PlaceOrder().WithShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE")
            .Then().ShouldSucceed()
            .And().Order()
            .HasShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE")
            .HasCountry("DE");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-001.16")]
    public async Task QuickOrderShouldHaveNoShippingAddress(Channel channel)
    {
        await Scenario(channel)
            .When().PlaceOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasNoShippingAddress();
    }
}

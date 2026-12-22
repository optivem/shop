using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class ViewOrderPositiveTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-002.4")]
    [Trait("tag", "UC-002.5")]
    public async Task ShouldBeAbleToViewOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Product().WithSku("BOOK-123").WithUnitPrice("20.00")
            .And().Country().WithCode("US").WithTaxRate("0.10")
            .And().Coupon().WithCouponCode("SUMMER2025").WithDiscountRate("0.10")
            .And().Order().WithSku("BOOK-123").WithQuantity("5").WithCountry("US").WithCouponCode("SUMMER2025")
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasOrderNumberPrefix("ORD-")
            .HasSku("BOOK-123")
            .HasQuantity(5)
            .HasCountry("US")
            .HasUnitPrice("20.00")
            .HasAppliedCoupon("SUMMER2025")
            .HasDiscountRate("0.10")
            .HasTaxRate("0.10")
            .HasStatus(OrderStatus.Placed);
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    public async Task CustomerShouldBeAbleToViewOwnOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsCustomer()
            .When().ViewOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    public async Task SameCustomerAliasShouldResolveToSameCustomer(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer("B")
            .And().LoggedInAsCustomer("B")
            .When().ViewOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    public async Task AdminShouldBeAbleToViewCustomerOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsAdmin()
            .When().ViewOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-011.1")]
    public async Task AdminShouldBeAbleToViewAnotherCustomersOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer("B")
            .And().LoggedInAsAdmin()
            .When().ViewOrder()
            .Then().ShouldSucceed();
    }

    [Theory]
    [ChannelData(ChannelType.API, AlsoForFirstRow = new[] { ChannelType.UI })]
    [ChannelInlineData(OrderStatus.Delivered)]
    [ChannelInlineData(OrderStatus.Cancelled)]
    [Trait("tag", "UC-002.5")]
    public async Task ShouldShowTheStatusOfTheOrder(Channel channel, OrderStatus status)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(status)
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(status);
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-002.4")]
    [Trait("tag", "UC-002.5")]
    public async Task ShouldShowTheTrackingNumberAndStatusOfAShippedOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer().WithStatus(OrderStatus.Shipped)
            .And().LoggedInAsCustomer()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(OrderStatus.Shipped)
            .HasTrackingNumberFromCarrier();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-002.4")]
    public async Task ShouldShowNoAppliedCouponWhenTheOrderUsedNone(Channel channel)
    {
        await Scenario(channel)
            .Given().Order()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasNoAppliedCoupon();
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [Trait("tag", "UC-002.11")]
    public async Task ShouldAskAnAnonymousVisitorToSignInAndReturnToTheOrderDetails(Channel channel)
    {
        await Scenario(channel)
            .Given().Order()
            .And().NotLoggedIn()
            .When().ViewOrder().WithSignInWhenAsked()
            .Then().ShouldSucceed()
            .And().Order()
            .HasOrderNumberPrefix("ORD-")
            .HasStatus(OrderStatus.Placed);
    }
}

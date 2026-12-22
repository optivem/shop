using static Dsl.Core.Scenario.ScenarioDefaults;
using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Driver.Port.Dtos;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class CancelOrderNegativeTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.API)]
    [ChannelInlineData("NON-EXISTENT-ORDER-99999", "Order NON-EXISTENT-ORDER-99999 does not exist.")]
    [ChannelInlineData("NON-EXISTENT-ORDER-88888", "Order NON-EXISTENT-ORDER-88888 does not exist.")]
    [ChannelInlineData("NON-EXISTENT-ORDER-77777", "Order NON-EXISTENT-ORDER-77777 does not exist.")]
    [Trait("tag", "UC-003.6")]
    public async Task ShouldNotCancelNonExistentOrder(Channel channel, string orderNumber, string expectedErrorMessage)
    {
        await Scenario(channel)
            .When().CancelOrder().WithOrderNumber(orderNumber)
            .Then().ShouldFail()
            .ErrorMessage(expectedErrorMessage);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.7")]
    public async Task ShouldNotCancelAlreadyCancelledOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(OrderStatus.Cancelled)
            .When().CancelOrder()
            .Then().ShouldFail()
            .ErrorMessage("Order has already been cancelled");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.8")]
    public async Task ShouldNotCancelDeliveredOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(OrderStatus.Delivered)
            .When().CancelOrder()
            .Then().ShouldFail()
            .ErrorMessage("Order cannot be cancelled in its current status");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.8")]
    public async Task ShouldNotCancelShippedOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(OrderStatus.Shipped)
            .When().CancelOrder()
            .Then().ShouldFail()
            .ErrorMessage("Order cannot be cancelled in its current status")
            .And().Order()
            .HasStatus(OrderStatus.Shipped);
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.6")]
    public async Task CannotCancelNonExistentOrder(Channel channel)
    {
        await Scenario(channel)
            .When().CancelOrder().WithOrderNumber("non-existent-order-12345")
            .Then().ShouldFail()
            .ErrorMessage("Order non-existent-order-12345 does not exist.");
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.6")]
    public async Task CustomerShouldNotBeAbleToCancelAnotherCustomersOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer("B")
            .And().LoggedInAsCustomer("A")
            .When().CancelOrder()
            .Then().ShouldFail()
            .ErrorMessage($"Order {DefaultOrderNumber} does not exist.");
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [ChannelInlineData(OrderStatus.Cancelled)]
    [ChannelInlineData(OrderStatus.Delivered)]
    [Trait("tag", "UC-003.2")]
    public async Task ShouldNotOfferToCancelAnOrderThatIsNoLongerPlaced(Channel channel, OrderStatus status)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(status)
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .DoesNotOfferCancelOrder();
    }
}

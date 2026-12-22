using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;
using static SystemTests.Commons.Constants.ErrorMessages;

namespace SystemTests.Latest.AcceptanceTests;

public class ShipOrderNegativeTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.API)]
    [ChannelInlineData(OrderStatus.Cancelled)]
    [ChannelInlineData(OrderStatus.Shipped)]
    [ChannelInlineData(OrderStatus.Delivered)]
    [Trait("tag", "UC-012.9")]
    public async Task ShouldNotShipOrderThatIsNotPlaced(Channel channel, OrderStatus status)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer().WithStatus(status)
            .And().LoggedInAsAdmin()
            .When().ShipOrder()
            .Then().ShouldFail()
            .ErrorMessage("Order cannot be shipped in its current status")
            .And().Order()
            .HasStatus(status);
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [ChannelInlineData(OrderStatus.Cancelled)]
    [ChannelInlineData(OrderStatus.Delivered)]
    [Trait("tag", "UC-012.9")]
    public async Task ShouldNotOfferToShipAnOrderThatIsNotPlaced(Channel channel, OrderStatus status)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer().WithStatus(status)
            .And().LoggedInAsAdmin()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .DoesNotOfferShipOrder();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-012.10")]
    public async Task CustomerShouldNotBeAbleToShipOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsCustomer()
            .When().ShipOrder()
            .Then().ShouldFail()
            .ErrorMessage(PermissionDenied)
            .And().Order()
            .HasStatus(OrderStatus.Placed);
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [Trait("tag", "UC-012.10")]
    public async Task CustomerShouldNotBeOfferedShipOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsCustomer()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .DoesNotOfferShipOrder();
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [Trait("tag", "UC-012.12")]
    public async Task ShouldOfferNeitherShipNorCancelOnceTheOrderIsShipped(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer().WithStatus(OrderStatus.Shipped)
            .And().LoggedInAsAdmin()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .DoesNotOfferShipOrder()
            .DoesNotOfferCancelOrder();
    }

    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-012.13")]
    public async Task ShouldNotShipNonExistentOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().LoggedInAsAdmin()
            .When().ShipOrder().WithOrderNumber("NON-EXISTENT-ORDER-99999")
            .Then().ShouldFail()
            .ErrorMessage("Order NON-EXISTENT-ORDER-99999 does not exist.");
    }
}

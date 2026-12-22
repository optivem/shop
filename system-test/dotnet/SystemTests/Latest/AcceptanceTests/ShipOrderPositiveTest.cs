using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class ShipOrderPositiveTest : BaseAcceptanceTest
{
    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-012.1")]
    public async Task ShouldBeShippedWithTheCarriersTrackingNumber(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsAdmin()
            .When().ShipOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(OrderStatus.Shipped)
            .HasTrackingNumberFromCarrier();
    }

    [Theory]
    [ChannelData(ChannelType.UI)]
    [Trait("tag", "UC-012.9")]
    public async Task ShouldOfferToShipAPlacedOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsAdmin()
            .When().ViewOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .OffersShipOrder();
    }

    [Theory]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-012.10")]
    public async Task AdminShouldBeAbleToShipAnotherCustomersOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer("B")
            .And().LoggedInAsAdmin()
            .When().ShipOrder()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(OrderStatus.Shipped)
            .HasTrackingNumberFromCarrier();
    }
}

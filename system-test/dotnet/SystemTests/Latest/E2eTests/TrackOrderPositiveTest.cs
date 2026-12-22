using SystemTests.Latest.E2eTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.E2eTests;

// The carrier side runs for real here: the carrier numbers the shipment itself and is told that it was delivered.
public class TrackOrderPositiveTest : BaseE2eTest
{
    [Theory]
    [ChannelData(ChannelType.API)]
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
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-015.3")]
    public async Task ShouldBeDeliveredWhenTheCarrierReportsDelivery(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer().WithStatus(OrderStatus.Shipped)
            .And().LoggedInAsCustomer()
            .When().CarrierReportsDelivery()
            .Then().ShouldSucceed()
            .And().Order()
            .HasStatus(OrderStatus.Delivered)
            .HasTrackingNumberFromCarrier();
    }
}

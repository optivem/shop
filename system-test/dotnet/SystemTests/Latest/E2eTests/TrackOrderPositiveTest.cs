using SystemTests.Latest.E2eTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.E2eTests;

// The carrier side runs for real here: the carrier numbers the shipment itself and is told that it was delivered.
public class TrackOrderPositiveTest : BaseE2eTest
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
    [ChannelData(ChannelType.UI, ChannelType.API)]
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

    // No message check: this suite runs on the real clock, and in the December 31 blackout the refusal reads differently.
    [Theory]
    [ChannelData(ChannelType.API)]
    [Trait("tag", "UC-003.8")]
    public async Task ShouldNotCancelShippedOrder(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().WithStatus(OrderStatus.Shipped)
            .When().CancelOrder()
            .Then().ShouldFail()
            .And().Order()
            .HasStatus(OrderStatus.Shipped);
    }
}

using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Common.Domain;
using Optivem.Testing;

namespace SystemTests.Latest.AcceptanceTests;

public class TrackOrderPositiveTest : BaseAcceptanceTest
{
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
}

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
}

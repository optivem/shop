using Common.Domain;
using SystemTests.Latest.AcceptanceTests.Base;
using Dsl.Core.UseCase;
using Optivem.Testing;
using Xunit;

namespace SystemTests.Latest.AcceptanceTests;

[Collection("Isolated")]
[Trait("Category", "isolated")]
public class ShipOrderNegativeIsolatedTest : BaseAcceptanceTest
{
    [Theory]
    [Isolated("takes the shared carrier stub down; parallel runs that ship orders would clash on it")]
    [ChannelData(ChannelType.UI, ChannelType.API)]
    [Trait("tag", "UC-012.11")]
    public async Task ShouldKeepTheOrderPlacedWhenTheCarrierIsUnavailable(Channel channel)
    {
        await Scenario(channel)
            .Given().Order().PlacedByCustomer()
            .And().LoggedInAsAdmin()
            .When().ShipOrder().WithCarrierUnavailable()
            .Then().ShouldFail()
            .ErrorMessage("Shipping is temporarily unavailable")
            .And().Order()
            .HasStatus(OrderStatus.Placed)
            .HasNoTrackingNumber();
    }
}

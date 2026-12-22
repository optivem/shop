using Common;
using Driver.Adapter.External.Carrier;
using Driver.Port.External.Carrier.Dtos;
using Dsl.Port;
using Shouldly;

namespace SystemTests.Latest.ExternalSystemContractTests.Carrier;

// Isolated: the stub's one create-shipment endpoint answers one tracking number at a time, so no other test may stage it meanwhile.
[Collection("Isolated")]
[Trait("Category", "isolated")]
public class CarrierStubContractIsolatedTest : BaseCarrierContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;

    // Scenarios run in parallel against one stub, so what one stages must not change another's answers.
    [Fact]
    public async Task ShouldKeepEachOrdersShipmentApart()
    {
        var carrierBaseUrl = LoadConfiguration().CarrierBaseUrl;
        await using var driver = new CarrierStubDriver(carrierBaseUrl);
        await using var otherDriver = new CarrierStubDriver(carrierBaseUrl);
        (await driver.ReturnsShipmentCreatedForAsync("ORD-2001", "TRK-002001")).ShouldBeSuccess();
        (await otherDriver.ReturnsShipmentCreatedForAsync("ORD-2002", "TRK-002002")).ShouldBeSuccess();
        (await driver.ReturnsShipmentStatusAsync("TRK-002001", "DELIVERED")).ShouldBeSuccess();

        var created = await driver.CreateShipmentAsync(new CreateShipmentRequest { OrderNumber = "ORD-2001" });
        var otherCreated = await driver.CreateShipmentAsync(new CreateShipmentRequest { OrderNumber = "ORD-2002" });
        var delivered = await driver.GetShipmentAsync("TRK-002001");
        var other = await driver.GetShipmentAsync("TRK-002002");

        created.ShouldBeSuccess().Value.TrackingNumber.ShouldBe("TRK-002001");
        otherCreated.ShouldBeSuccess().Value.TrackingNumber.ShouldBe("TRK-002002");
        delivered.ShouldBeSuccess().Value.Status.ShouldBe("DELIVERED");
        delivered.Value.OrderNumber.ShouldBe("ORD-2001");
        other.ShouldBeSuccess().Value.Status.ShouldBe("IN_TRANSIT");
    }
}

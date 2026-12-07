using Driver.Adapter.External.Carrier;
using Driver.Port.External.Carrier;
using Driver.Port.External.Carrier.Dtos;
using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Carrier;

/// <summary>
/// What the Carrier promises: it creates a shipment with a tracking number and reports the shipment's status,
/// in transit until it is delivered. The simulator numbers its shipments itself; the stub is told the numbers and statuses.
/// </summary>
public abstract class BaseCarrierContractTest : BaseConfigurableTest, IAsyncLifetime
{
    private const string StagedTrackingNumber = "TRK-000123";

    private ICarrierDriver _driver = null!;

    protected abstract ExternalSystemMode? FixedExternalSystemMode { get; }

    protected sealed override ExternalSystemMode? GetFixedExternalSystemMode() => FixedExternalSystemMode;

    public Task InitializeAsync()
    {
        var configuration = LoadConfiguration();
        _driver = configuration.ExternalSystemMode switch
        {
            ExternalSystemMode.Real => new CarrierRealDriver(configuration.CarrierBaseUrl),
            ExternalSystemMode.Stub => new CarrierStubDriver(configuration.CarrierBaseUrl),
            _ => throw new InvalidOperationException($"Unknown external system mode: {configuration.ExternalSystemMode}")
        };
        return Task.CompletedTask;
    }

    public async Task DisposeAsync()
    {
        if (_driver != null)
            await _driver.DisposeAsync();
    }

    [Fact]
    public async Task ShouldBeAbleToGoToCarrier()
    {
        var result = await _driver.GoToCarrierAsync();

        Assert.True(result.IsSuccess, $"go to carrier failed: {result.Error}");
    }

    [Fact]
    public async Task ShouldCreateShipmentWithTrackingNumber()
    {
        Assert.True((await _driver.ReturnsShipmentCreatedAsync(StagedTrackingNumber)).IsSuccess);

        var result = await _driver.CreateShipmentAsync(ShipmentFor("ORD-1001"));

        Assert.True(result.IsSuccess, $"create shipment failed: {result.Error}");
        Assert.False(string.IsNullOrWhiteSpace(result.Value.TrackingNumber));
        Assert.Equal("IN_TRANSIT", result.Value.Status);
    }

    [Fact]
    public async Task ShouldReturnTrackingOfShipmentInTransit()
    {
        var trackingNumber = await CreateShipmentAsync();
        Assert.True((await _driver.ReturnsShipmentStatusAsync(trackingNumber, "IN_TRANSIT")).IsSuccess);

        var result = await _driver.GetShipmentAsync(trackingNumber);

        Assert.True(result.IsSuccess, $"get shipment failed: {result.Error}");
        Assert.Equal(trackingNumber, result.Value.TrackingNumber);
        Assert.Equal("IN_TRANSIT", result.Value.Status);
    }

    [Fact]
    public async Task ShouldReturnTrackingOfDeliveredShipment()
    {
        var trackingNumber = await CreateShipmentAsync();
        Assert.True((await _driver.ReturnsShipmentStatusAsync(trackingNumber, "DELIVERED")).IsSuccess);

        var result = await _driver.GetShipmentAsync(trackingNumber);

        Assert.True(result.IsSuccess, $"get shipment failed: {result.Error}");
        Assert.Equal("DELIVERED", result.Value.Status);
    }

    private async Task<string> CreateShipmentAsync()
    {
        Assert.True((await _driver.ReturnsShipmentCreatedAsync(StagedTrackingNumber)).IsSuccess);
        var created = await _driver.CreateShipmentAsync(ShipmentFor("ORD-1001"));
        Assert.True(created.IsSuccess, $"create shipment failed: {created.Error}");
        return created.Value.TrackingNumber;
    }

    private static CreateShipmentRequest ShipmentFor(string orderNumber)
        => new CreateShipmentRequest { OrderNumber = orderNumber };
}

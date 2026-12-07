using Common;
using Driver.Adapter.External.Carrier.Client;
using Driver.Adapter.External.Carrier.Client.Dtos;
using Driver.Port.External.Carrier.Dtos.Error;

namespace Driver.Adapter.External.Carrier;

public class CarrierStubDriver : BaseCarrierDriver<CarrierStubClient>
{
    private const string InTransit = "IN_TRANSIT";

    public CarrierStubDriver(string baseUrl) : base(new CarrierStubClient(baseUrl))
    {
    }

    public override async ValueTask DisposeAsync()
    {
        await _client.RemoveStubsAsync();
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedAsync(string trackingNumber)
        => _client.ConfigureCreateShipmentAsync(new ExtShipmentResponse { TrackingNumber = trackingNumber, Status = InTransit })
            .MapErrorAsync(MapError);

    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentStatusAsync(string trackingNumber, string status)
        => _client.ConfigureGetShipmentAsync(new ExtShipmentResponse { TrackingNumber = trackingNumber, Status = status })
            .MapErrorAsync(MapError);
}

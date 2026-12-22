using Common;
using Driver.Adapter.External.Carrier.Client;
using Driver.Adapter.External.Carrier.Client.Dtos;
using Driver.Port.External.Carrier.Dtos.Error;

namespace Driver.Adapter.External.Carrier;

public class CarrierStubDriver : BaseCarrierDriver<CarrierStubClient>
{
    private const string InTransit = "IN_TRANSIT";

    // The order of each shipment staged for one, by tracking number, so a later status still names its order.
    private readonly Dictionary<string, string> _orderNumbers = new();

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

    public override async Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedForAsync(string orderNumber, string trackingNumber)
    {
        _orderNumbers[trackingNumber] = orderNumber;
        var created = await _client.ConfigureCreateShipmentForAsync(orderNumber,
                new ExtShipmentResponse { TrackingNumber = trackingNumber, OrderNumber = orderNumber, Status = InTransit })
            .MapErrorAsync(MapError);
        return created.IsSuccess ? await ReturnsShipmentStatusAsync(trackingNumber, InTransit) : created;
    }

    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsUnavailableAsync()
        => _client.ConfigureCreateShipmentUnavailableAsync()
            .MapErrorAsync(MapError);

    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentStatusAsync(string trackingNumber, string status)
        => _client.ConfigureGetShipmentAsync(new ExtShipmentResponse
            {
                TrackingNumber = trackingNumber,
                OrderNumber = _orderNumbers.GetValueOrDefault(trackingNumber),
                Status = status
            })
            .MapErrorAsync(MapError);
}

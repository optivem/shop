using Common;
using Driver.Adapter.External.Carrier.Client;
using Driver.Port.External.Carrier.Dtos.Error;

namespace Driver.Adapter.External.Carrier;

public class CarrierRealDriver : BaseCarrierDriver<CarrierRealClient>
{
    private const string Delivered = "DELIVERED";

    public CarrierRealDriver(string baseUrl) : base(new CarrierRealClient(baseUrl))
    {
    }

    // The simulator numbers its own shipments, so there is nothing to stage.
    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedAsync(string trackingNumber)
        => Task.FromResult(Result.Success<CarrierErrorResponse>());

    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedForAsync(string orderNumber, string trackingNumber)
        => Task.FromResult(Result.Success<CarrierErrorResponse>());

    // The simulator can't be made unavailable, so there is nothing to stage.
    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsUnavailableAsync()
        => Task.FromResult(Result.Success<CarrierErrorResponse>());

    // A new shipment is IN_TRANSIT; only a delivery has to be reported to the simulator.
    public override Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentStatusAsync(string trackingNumber, string status)
        => status == Delivered
            ? _client.MarkDeliveredAsync(trackingNumber).MapErrorAsync(MapError)
            : Task.FromResult(Result.Success<CarrierErrorResponse>());
}

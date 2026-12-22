using Common;
using Driver.Adapter.External.Carrier.Client;
using Driver.Adapter.External.Carrier.Client.Dtos;
using Driver.Adapter.External.Carrier.Client.Dtos.Error;
using Driver.Port.External.Carrier;
using Driver.Port.External.Carrier.Dtos;
using Driver.Port.External.Carrier.Dtos.Error;

namespace Driver.Adapter.External.Carrier;

public abstract class BaseCarrierDriver<TClient> : ICarrierDriver where TClient : BaseCarrierClient
{
    protected readonly TClient _client;
    private bool _disposed;

    protected BaseCarrierDriver(TClient client)
    {
        _client = client;
    }

    public void Dispose()
    {
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    public virtual ValueTask DisposeAsync()
    {
        Dispose(true);
        GC.SuppressFinalize(this);
        return ValueTask.CompletedTask;
    }

    protected virtual void Dispose(bool disposing)
    {
        if (_disposed) return;
        if (disposing)
            _client?.Dispose();
        _disposed = true;
    }

    public virtual Task<Result<VoidValue, CarrierErrorResponse>> GoToCarrierAsync()
        => _client.CheckHealthAsync()
            .MapErrorAsync(MapError);

    public virtual Task<Result<ShipmentResponse, CarrierErrorResponse>> CreateShipmentAsync(CreateShipmentRequest request)
        => _client.CreateShipmentAsync(new ExtCreateShipmentRequest { OrderNumber = request.OrderNumber })
            .MapAsync(ToShipment)
            .MapErrorAsync(MapError);

    public virtual Task<Result<ShipmentResponse, CarrierErrorResponse>> GetShipmentAsync(string trackingNumber)
        => _client.GetShipmentAsync(trackingNumber)
            .MapAsync(ToShipment)
            .MapErrorAsync(MapError);

    public abstract Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedAsync(string trackingNumber);

    public abstract Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedForAsync(string orderNumber, string trackingNumber);

    public abstract Task<Result<VoidValue, CarrierErrorResponse>> ReturnsUnavailableAsync();

    public abstract Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentStatusAsync(string trackingNumber, string status);

    private static ShipmentResponse ToShipment(ExtShipmentResponse ext)
        => new ShipmentResponse { TrackingNumber = ext.TrackingNumber, OrderNumber = ext.OrderNumber, Status = ext.Status };

    protected static CarrierErrorResponse MapError(ExtCarrierErrorResponse errorResponse)
        => new CarrierErrorResponse { Message = errorResponse.Message };
}

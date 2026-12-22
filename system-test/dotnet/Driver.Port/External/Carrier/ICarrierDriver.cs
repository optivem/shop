using Common;
using Driver.Port.External.Carrier.Dtos;
using Driver.Port.External.Carrier.Dtos.Error;

namespace Driver.Port.External.Carrier;

public interface ICarrierDriver : IDisposable, IAsyncDisposable
{
    Task<Result<VoidValue, CarrierErrorResponse>> GoToCarrierAsync();

    Task<Result<ShipmentResponse, CarrierErrorResponse>> CreateShipmentAsync(CreateShipmentRequest request);

    Task<Result<ShipmentResponse, CarrierErrorResponse>> GetShipmentAsync(string trackingNumber);

    /// <summary>The next shipment created gets this tracking number. The real carrier numbers its own shipments, so it does nothing there.</summary>
    Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedAsync(string trackingNumber);

    /// <summary>
    /// The shipment created for this order gets this tracking number and is IN_TRANSIT; other orders' shipments are not
    /// affected. The real carrier numbers its own shipments, so it does nothing there.
    /// </summary>
    Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentCreatedForAsync(string orderNumber, string trackingNumber);

    /// <summary>Creating a shipment fails as the carrier being unavailable. The real carrier can't be made unavailable, so it does nothing there.</summary>
    Task<Result<VoidValue, CarrierErrorResponse>> ReturnsUnavailableAsync();

    /// <summary>The shipment is reported with this status (IN_TRANSIT or DELIVERED). The real carrier starts IN_TRANSIT and is told when it is delivered.</summary>
    Task<Result<VoidValue, CarrierErrorResponse>> ReturnsShipmentStatusAsync(string trackingNumber, string status);
}

using Common;
using Driver.Adapter.External.Carrier.Client.Dtos.Error;

namespace Driver.Adapter.External.Carrier.Client;

public class CarrierRealClient : BaseCarrierClient
{
    public CarrierRealClient(string baseUrl) : base(baseUrl)
    {
    }

    /// <summary>A simulator-only control: tells the simulator the shipment was delivered, as the real carrier would report it.</summary>
    public Task<Result<VoidValue, ExtCarrierErrorResponse>> MarkDeliveredAsync(string trackingNumber)
        => _httpClient.PostAsync($"{ShipmentsEndpoint}/{trackingNumber}/deliver");
}

using Common;
using Driver.Adapter.External.Carrier.Client.Dtos;
using Driver.Adapter.External.Carrier.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;

namespace Driver.Adapter.External.Carrier.Client;

public abstract class BaseCarrierClient : IDisposable
{
    private const string HealthEndpoint = "/health";
    protected const string ShipmentsEndpoint = "/api/shipments";

    protected readonly JsonHttpClient<ExtCarrierErrorResponse> _httpClient;
    private bool _disposed;

    protected BaseCarrierClient(string baseUrl)
    {
        _httpClient = new JsonHttpClient<ExtCarrierErrorResponse>(baseUrl);
    }

    public void Dispose()
    {
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    protected virtual void Dispose(bool disposing)
    {
        if (_disposed) return;
        if (disposing)
            _httpClient?.Dispose();
        _disposed = true;
    }

    public Task<Result<VoidValue, ExtCarrierErrorResponse>> CheckHealthAsync()
        => _httpClient.GetAsync(HealthEndpoint);

    public Task<Result<ExtShipmentResponse, ExtCarrierErrorResponse>> CreateShipmentAsync(ExtCreateShipmentRequest request)
        => _httpClient.PostAsync<ExtShipmentResponse>(ShipmentsEndpoint, request);

    public Task<Result<ExtShipmentResponse, ExtCarrierErrorResponse>> GetShipmentAsync(string trackingNumber)
        => _httpClient.GetAsync<ExtShipmentResponse>($"{ShipmentsEndpoint}/{trackingNumber}");
}

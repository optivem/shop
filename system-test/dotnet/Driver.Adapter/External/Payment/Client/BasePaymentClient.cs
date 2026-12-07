using Common;
using Driver.Adapter.External.Payment.Client.Dtos;
using Driver.Adapter.External.Payment.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;

namespace Driver.Adapter.External.Payment.Client;

public abstract class BasePaymentClient : IDisposable
{
    private const string HealthEndpoint = "/health";
    private const string PaymentsEndpoint = "/api/payments";

    protected readonly JsonHttpClient<ExtPaymentErrorResponse> _httpClient;
    private bool _disposed;

    protected BasePaymentClient(string baseUrl)
    {
        _httpClient = new JsonHttpClient<ExtPaymentErrorResponse>(baseUrl);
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

    public Task<Result<VoidValue, ExtPaymentErrorResponse>> CheckHealthAsync()
        => _httpClient.GetAsync(HealthEndpoint);

    public Task<Result<ExtPayResponse, ExtPaymentErrorResponse>> PayAsync(ExtPayRequest request)
        => _httpClient.PostAsync<ExtPayResponse>(PaymentsEndpoint, request);
}

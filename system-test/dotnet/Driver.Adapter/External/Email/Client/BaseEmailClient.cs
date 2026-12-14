using Common;
using Driver.Adapter.External.Email.Client.Dtos;
using Driver.Adapter.External.Email.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;

namespace Driver.Adapter.External.Email.Client;

public abstract class BaseEmailClient : IDisposable
{
    private const string HealthEndpoint = "/health";
    private const string EmailsEndpoint = "/api/emails";

    protected readonly JsonHttpClient<ExtEmailErrorResponse> _httpClient;
    private bool _disposed;

    protected BaseEmailClient(string baseUrl)
    {
        _httpClient = new JsonHttpClient<ExtEmailErrorResponse>(baseUrl);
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

    public Task<Result<VoidValue, ExtEmailErrorResponse>> CheckHealthAsync()
        => _httpClient.GetAsync(HealthEndpoint);

    public Task<Result<ExtEmailResponse, ExtEmailErrorResponse>> SendAsync(ExtSendEmailRequest request)
        => _httpClient.PostAsync<ExtEmailResponse>(EmailsEndpoint, request);

    public Task<Result<ExtEmailResponse, ExtEmailErrorResponse>> FindSentAsync(string id)
        => _httpClient.GetAsync<ExtEmailResponse>(EmailsEndpoint + "/" + id);
}

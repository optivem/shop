using Common;
using Driver.Adapter.External.Payment.Client;
using Driver.Adapter.External.Payment.Client.Dtos;
using Driver.Adapter.External.Payment.Client.Dtos.Error;
using Driver.Port.External.Payment;
using Driver.Port.External.Payment.Dtos;
using Driver.Port.External.Payment.Dtos.Error;

namespace Driver.Adapter.External.Payment;

public abstract class BasePaymentDriver<TClient> : IPaymentDriver where TClient : BasePaymentClient
{
    protected readonly TClient _client;
    private bool _disposed;

    protected BasePaymentDriver(TClient client)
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

    public virtual Task<Result<VoidValue, PaymentErrorResponse>> GoToPaymentAsync()
        => _client.CheckHealthAsync()
            .MapErrorAsync(MapError);

    public virtual Task<Result<PayResponse, PaymentErrorResponse>> PayAsync(PayRequest request)
        => _client.PayAsync(new ExtPayRequest { Amount = request.Amount, PaymentToken = request.PaymentToken })
            .MapAsync(response => new PayResponse
            {
                Status = response.Status,
                PaymentReference = response.PaymentReference,
                Amount = response.Amount
            })
            .MapErrorAsync(MapError);

    public abstract Task<Result<VoidValue, PaymentErrorResponse>> ReturnsApprovedAsync(string paymentReference);

    public abstract Task<Result<VoidValue, PaymentErrorResponse>> ReturnsDeclinedAsync();

    public abstract Task<Result<VoidValue, PaymentErrorResponse>> ReturnsUnavailableAsync();

    protected static PaymentErrorResponse MapError(ExtPaymentErrorResponse errorResponse)
        => new PaymentErrorResponse { Message = errorResponse.Message };
}

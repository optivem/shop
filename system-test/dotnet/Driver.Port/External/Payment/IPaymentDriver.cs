using Common;
using Driver.Port.External.Payment.Dtos;
using Driver.Port.External.Payment.Dtos.Error;

namespace Driver.Port.External.Payment;

public interface IPaymentDriver : IDisposable, IAsyncDisposable
{
    Task<Result<VoidValue, PaymentErrorResponse>> GoToPaymentAsync();

    Task<Result<PayResponse, PaymentErrorResponse>> PayAsync(PayRequest request);

    /// <summary>The next payments are approved with this reference. The real provider is not configurable, so it does nothing there.</summary>
    Task<Result<VoidValue, PaymentErrorResponse>> ReturnsApprovedAsync(string paymentReference);

    /// <summary>The next payments are declined. The real provider is not configurable, so it does nothing there.</summary>
    Task<Result<VoidValue, PaymentErrorResponse>> ReturnsDeclinedAsync();

    /// <summary>The next payments find the provider unavailable. The real provider is not configurable, so it does nothing there.</summary>
    Task<Result<VoidValue, PaymentErrorResponse>> ReturnsUnavailableAsync();
}

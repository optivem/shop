using Common;
using Driver.Adapter.External.Payment.Client;
using Driver.Port.External.Payment.Dtos.Error;

namespace Driver.Adapter.External.Payment;

public class PaymentRealDriver : BasePaymentDriver<PaymentRealClient>
{
    public PaymentRealDriver(string baseUrl) : base(new PaymentRealClient(baseUrl))
    {
    }

    // The simulator is not configured by the tests: it picks the outcome from the payment token.
    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsApprovedAsync(string paymentReference)
        => Task.FromResult(Result.Success<PaymentErrorResponse>());

    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsDeclinedAsync()
        => Task.FromResult(Result.Success<PaymentErrorResponse>());

    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsUnavailableAsync()
        => Task.FromResult(Result.Success<PaymentErrorResponse>());
}

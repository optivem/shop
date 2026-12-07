using Common;
using Driver.Adapter.External.Payment.Client;
using Driver.Adapter.External.Payment.Client.Dtos;
using Driver.Port.External.Payment.Dtos.Error;

namespace Driver.Adapter.External.Payment;

public class PaymentStubDriver : BasePaymentDriver<PaymentStubClient>
{
    private const string Approved = "APPROVED";
    private const string Declined = "DECLINED";

    public PaymentStubDriver(string baseUrl) : base(new PaymentStubClient(baseUrl))
    {
    }

    public override async ValueTask DisposeAsync()
    {
        await _client.RemoveStubsAsync();
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsApprovedAsync(string paymentReference)
        => _client.ConfigurePayAsync(new ExtPayResponse { Status = Approved, PaymentReference = paymentReference })
            .MapErrorAsync(MapError);

    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsDeclinedAsync()
        => _client.ConfigurePayAsync(new ExtPayResponse { Status = Declined, Reason = "Card declined" })
            .MapErrorAsync(MapError);

    public override Task<Result<VoidValue, PaymentErrorResponse>> ReturnsUnavailableAsync()
        => _client.ConfigureUnavailableAsync()
            .MapErrorAsync(MapError);
}

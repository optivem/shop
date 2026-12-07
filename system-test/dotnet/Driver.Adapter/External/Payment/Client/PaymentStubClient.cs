using Common;
using Driver.Adapter.External.Payment.Client.Dtos;
using Driver.Adapter.External.Payment.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;
using Driver.Adapter.Shared.Client.WireMock;

namespace Driver.Adapter.External.Payment.Client;

public class PaymentStubClient : BasePaymentClient
{
    private const string WireMockPaymentsEndpoint = "/payment/api/payments";

    private readonly JsonWireMockClient _wireMockClient;

    public PaymentStubClient(string baseUrl) : base(baseUrl)
    {
        _wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Task<Result<VoidValue, ExtPaymentErrorResponse>> ConfigurePayAsync(ExtPayResponse response)
        => _wireMockClient.StubPostAsync(WireMockPaymentsEndpoint, HttpStatus.Ok, response)
            .MapErrorAsync(ExtPaymentErrorResponse.From);

    public Task<Result<VoidValue, ExtPaymentErrorResponse>> ConfigureUnavailableAsync()
        => _wireMockClient.StubPostAsync(WireMockPaymentsEndpoint, HttpStatus.ServiceUnavailable,
                ExtPaymentErrorResponse.From("Payment provider is temporarily unavailable"))
            .MapErrorAsync(ExtPaymentErrorResponse.From);

    public Task RemoveStubsAsync() => _wireMockClient.RemoveStubsAsync();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
            _wireMockClient?.Dispose();
        base.Dispose(disposing);
    }
}

using Common;
using Driver.Adapter.External.Email.Client.Dtos;
using Driver.Adapter.External.Email.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;
using Driver.Adapter.Shared.Client.WireMock;

namespace Driver.Adapter.External.Email.Client;

public class EmailStubClient : BaseEmailClient
{
    private const string WireMockEmailsEndpoint = "/email/api/emails";

    private readonly JsonWireMockClient _wireMockClient;

    public EmailStubClient(string baseUrl) : base(baseUrl)
    {
        _wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Task<Result<VoidValue, ExtEmailErrorResponse>> ConfigureSendAsync(ExtEmailResponse response)
        => _wireMockClient.StubPostAsync(WireMockEmailsEndpoint, HttpStatus.Accepted, response)
            .MapErrorAsync(ExtEmailErrorResponse.From);

    public Task<Result<VoidValue, ExtEmailErrorResponse>> ConfigureFindSentAsync(ExtEmailResponse response)
        => _wireMockClient.StubGetAsync(WireMockEmailsEndpoint + "/" + response.Id, HttpStatus.Ok, response)
            .MapErrorAsync(ExtEmailErrorResponse.From);

    public Task<Result<VoidValue, ExtEmailErrorResponse>> ConfigureUnavailableAsync()
        => _wireMockClient.StubPostAsync(WireMockEmailsEndpoint, HttpStatus.ServiceUnavailable,
                ExtEmailErrorResponse.From("Email service is temporarily unavailable"))
            .MapErrorAsync(ExtEmailErrorResponse.From);

    public Task RemoveStubsAsync() => _wireMockClient.RemoveStubsAsync();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
            _wireMockClient?.Dispose();
        base.Dispose(disposing);
    }
}

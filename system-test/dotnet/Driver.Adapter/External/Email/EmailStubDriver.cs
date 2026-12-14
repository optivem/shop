using Common;
using Driver.Adapter.External.Email.Client;
using Driver.Adapter.External.Email.Client.Dtos;
using Driver.Port.External.Email.Dtos;
using Driver.Port.External.Email.Dtos.Error;

namespace Driver.Adapter.External.Email;

public class EmailStubDriver : BaseEmailDriver<EmailStubClient>
{
    private const string Sent = "SENT";

    public EmailStubDriver(string baseUrl) : base(new EmailStubClient(baseUrl))
    {
    }

    public override async ValueTask DisposeAsync()
    {
        await _client.RemoveStubsAsync();
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    public override async Task<Result<VoidValue, EmailErrorResponse>> ReturnsAcceptedAsync(string id, SendEmailRequest request)
    {
        var ext = ToExt(request);
        var response = new ExtEmailResponse
        {
            Id = id,
            To = ext.To,
            Type = ext.Type,
            OrderNumber = ext.OrderNumber,
            Status = Sent
        };
        var sendStub = await _client.ConfigureSendAsync(response);
        if (sendStub.IsFailure)
            return Result.Failure<EmailErrorResponse>(MapError(sendStub.Error));
        return await _client.ConfigureFindSentAsync(response).MapErrorAsync(MapError);
    }

    public override Task<Result<VoidValue, EmailErrorResponse>> ReturnsUnavailableAsync()
        => _client.ConfigureUnavailableAsync()
            .MapErrorAsync(MapError);
}

using Common;
using Driver.Adapter.External.Email.Client;
using Driver.Port.External.Email.Dtos;
using Driver.Port.External.Email.Dtos.Error;

namespace Driver.Adapter.External.Email;

public class EmailRealDriver : BaseEmailDriver<EmailRealClient>
{
    public EmailRealDriver(string baseUrl) : base(new EmailRealClient(baseUrl))
    {
    }

    // The simulator is not configured by the tests: it picks the outcome from the recipient.
    public override Task<Result<VoidValue, EmailErrorResponse>> ReturnsAcceptedAsync(string id, SendEmailRequest request)
        => Task.FromResult(Result.Success<EmailErrorResponse>());

    public override Task<Result<VoidValue, EmailErrorResponse>> ReturnsUnavailableAsync()
        => Task.FromResult(Result.Success<EmailErrorResponse>());
}

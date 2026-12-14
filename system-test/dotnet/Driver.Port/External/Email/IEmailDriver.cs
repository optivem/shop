using Common;
using Driver.Port.External.Email.Dtos;
using Driver.Port.External.Email.Dtos.Error;

namespace Driver.Port.External.Email;

public interface IEmailDriver : IDisposable, IAsyncDisposable
{
    Task<Result<VoidValue, EmailErrorResponse>> GoToEmailAsync();

    Task<Result<EmailResponse, EmailErrorResponse>> SendAsync(SendEmailRequest request);

    /// <summary>Looks up a message the email service recorded, by the id it answered with.</summary>
    Task<Result<EmailResponse, EmailErrorResponse>> FindSentAsync(string id);

    /// <summary>The next send is accepted and recorded under this id. The simulator is not configurable, so it does nothing there.</summary>
    Task<Result<VoidValue, EmailErrorResponse>> ReturnsAcceptedAsync(string id, SendEmailRequest request);

    /// <summary>The next sends find the email service unavailable. The simulator is not configurable, so it does nothing there.</summary>
    Task<Result<VoidValue, EmailErrorResponse>> ReturnsUnavailableAsync();
}

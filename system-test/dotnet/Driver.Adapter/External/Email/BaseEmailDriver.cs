using Common;
using Driver.Adapter.External.Email.Client;
using Driver.Adapter.External.Email.Client.Dtos;
using Driver.Adapter.External.Email.Client.Dtos.Error;
using Driver.Port.External.Email;
using Driver.Port.External.Email.Dtos;
using Driver.Port.External.Email.Dtos.Error;

namespace Driver.Adapter.External.Email;

public abstract class BaseEmailDriver<TClient> : IEmailDriver where TClient : BaseEmailClient
{
    protected readonly TClient _client;
    private bool _disposed;

    protected BaseEmailDriver(TClient client)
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

    public virtual Task<Result<VoidValue, EmailErrorResponse>> GoToEmailAsync()
        => _client.CheckHealthAsync()
            .MapErrorAsync(MapError);

    public virtual Task<Result<EmailResponse, EmailErrorResponse>> SendAsync(SendEmailRequest request)
        => _client.SendAsync(ToExt(request))
            .MapAsync(ToPort)
            .MapErrorAsync(MapError);

    public virtual Task<Result<EmailResponse, EmailErrorResponse>> FindSentAsync(string id)
        => _client.FindSentAsync(id)
            .MapAsync(ToPort)
            .MapErrorAsync(MapError);

    public abstract Task<Result<VoidValue, EmailErrorResponse>> ReturnsAcceptedAsync(string id, SendEmailRequest request);

    public abstract Task<Result<VoidValue, EmailErrorResponse>> ReturnsUnavailableAsync();

    protected static ExtSendEmailRequest ToExt(SendEmailRequest request)
        => new ExtSendEmailRequest { To = request.To, Type = request.Type, OrderNumber = request.OrderNumber };

    private static EmailResponse ToPort(ExtEmailResponse ext)
        => new EmailResponse
        {
            Id = ext.Id,
            To = ext.To,
            Type = ext.Type,
            OrderNumber = ext.OrderNumber,
            Status = ext.Status
        };

    protected static EmailErrorResponse MapError(ExtEmailErrorResponse errorResponse)
        => new EmailErrorResponse { Message = errorResponse.Message };
}

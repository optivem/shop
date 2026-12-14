using Common;
using Driver.Adapter.External.Email;
using Driver.Port.External.Email;
using Driver.Port.External.Email.Dtos;
using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Email;

/// <summary>
/// What the Email service promises: it accepts a message and records it so it can be looked up, or it is unavailable.
/// The simulator picks the outcome from the recipient; the stub is told which outcome to give.
/// </summary>
public abstract class BaseEmailContractTest : BaseConfigurableTest, IAsyncLifetime
{
    private const string RecordedId = "EML-000123";
    private const string UnavailableRecipient = "unavailable@example.com";

    private IEmailDriver _driver = null!;

    protected abstract ExternalSystemMode? FixedExternalSystemMode { get; }

    protected sealed override ExternalSystemMode? GetFixedExternalSystemMode() => FixedExternalSystemMode;

    public Task InitializeAsync()
    {
        var configuration = LoadConfiguration();
        _driver = configuration.ExternalSystemMode switch
        {
            ExternalSystemMode.Real => new EmailRealDriver(EmailBaseUrl(configuration)),
            ExternalSystemMode.Stub => new EmailStubDriver(EmailBaseUrl(configuration)),
            _ => throw new InvalidOperationException($"Unknown external system mode: {configuration.ExternalSystemMode}")
        };
        return Task.CompletedTask;
    }

    public async Task DisposeAsync()
    {
        if (_driver != null)
            await _driver.DisposeAsync();
    }

    // The Email simulator and stub are served next to Payment, so the base URL is Payment's with /email in its place,
    // unless EMAIL_API_BASE_URL_<MODE> says otherwise.
    private static string EmailBaseUrl(Dsl.Core.Configuration configuration)
        => System.Environment.GetEnvironmentVariable("EMAIL_API_BASE_URL_" + configuration.ExternalSystemMode.ToString().ToUpper())
           ?? configuration.PaymentBaseUrl.Replace("/payment", "/email");

    [Fact]
    public async Task ShouldBeAbleToGoToEmail()
    {
        var result = await _driver.GoToEmailAsync();

        result.ShouldBeSuccess();
    }

    [Fact]
    public async Task ShouldAcceptAndRecordAnEmail()
    {
        var request = Email("customer@example.com");
        Assert.True((await _driver.ReturnsAcceptedAsync(RecordedId, request)).IsSuccess);

        var sent = await _driver.SendAsync(request);

        sent.ShouldBeSuccess();
        Assert.Equal("SENT", sent.Value.Status);
        Assert.False(string.IsNullOrWhiteSpace(sent.Value.Id));

        var found = await _driver.FindSentAsync(sent.Value.Id);

        found.ShouldBeSuccess();
        Assert.Equal("customer@example.com", found.Value.To);
        Assert.Equal("ORDER_PLACED", found.Value.Type);
        Assert.Equal("ORD-1001", found.Value.OrderNumber);
    }

    [Fact]
    public async Task ShouldFailWhenEmailServiceIsUnavailable()
    {
        Assert.True((await _driver.ReturnsUnavailableAsync()).IsSuccess);

        var result = await _driver.SendAsync(Email(UnavailableRecipient));

        Assert.True(result.IsFailure);
    }

    private static SendEmailRequest Email(string to)
        => new SendEmailRequest { To = to, Type = "ORDER_PLACED", OrderNumber = "ORD-1001" };
}

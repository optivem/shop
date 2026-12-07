using Driver.Adapter.External.Payment;
using Driver.Port.External.Payment;
using Driver.Port.External.Payment.Dtos;
using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Payment;

/// <summary>
/// What the Payment provider promises: it approves a payment with a reference, declines one, or is unavailable.
/// The simulator picks the outcome from the payment token; the stub is told which outcome to give.
/// </summary>
public abstract class BasePaymentContractTest : BaseConfigurableTest, IAsyncLifetime
{
    private const string ApprovedReference = "PAY-000123";

    private IPaymentDriver _driver = null!;

    protected abstract ExternalSystemMode? FixedExternalSystemMode { get; }

    protected sealed override ExternalSystemMode? GetFixedExternalSystemMode() => FixedExternalSystemMode;

    public Task InitializeAsync()
    {
        var configuration = LoadConfiguration();
        _driver = configuration.ExternalSystemMode switch
        {
            ExternalSystemMode.Real => new PaymentRealDriver(configuration.PaymentBaseUrl),
            ExternalSystemMode.Stub => new PaymentStubDriver(configuration.PaymentBaseUrl),
            _ => throw new InvalidOperationException($"Unknown external system mode: {configuration.ExternalSystemMode}")
        };
        return Task.CompletedTask;
    }

    public async Task DisposeAsync()
    {
        if (_driver != null)
            await _driver.DisposeAsync();
    }

    [Fact]
    public async Task ShouldBeAbleToGoToPayment()
    {
        var result = await _driver.GoToPaymentAsync();

        Assert.True(result.IsSuccess, $"go to payment failed: {result.Error}");
    }

    [Fact]
    public async Task ShouldApprovePaymentWithReference()
    {
        Assert.True((await _driver.ReturnsApprovedAsync(ApprovedReference)).IsSuccess);

        var result = await _driver.PayAsync(Pay("tok_approved"));

        Assert.True(result.IsSuccess, $"pay failed: {result.Error}");
        Assert.Equal("APPROVED", result.Value.Status);
        Assert.False(string.IsNullOrWhiteSpace(result.Value.PaymentReference));
    }

    [Fact]
    public async Task ShouldDeclinePaymentWithoutReference()
    {
        Assert.True((await _driver.ReturnsDeclinedAsync()).IsSuccess);

        var result = await _driver.PayAsync(Pay("tok_declined"));

        Assert.True(result.IsSuccess, $"pay failed: {result.Error}");
        Assert.Equal("DECLINED", result.Value.Status);
        Assert.Null(result.Value.PaymentReference);
    }

    [Fact]
    public async Task ShouldFailWhenPaymentProviderIsUnavailable()
    {
        Assert.True((await _driver.ReturnsUnavailableAsync()).IsSuccess);

        var result = await _driver.PayAsync(Pay("tok_unavailable"));

        Assert.True(result.IsFailure);
    }

    private static PayRequest Pay(string paymentToken)
        => new PayRequest { Amount = 25.00m, PaymentToken = paymentToken };
}

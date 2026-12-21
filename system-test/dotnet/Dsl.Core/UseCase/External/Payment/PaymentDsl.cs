using Driver.Port.External.Payment;
using Dsl.Core.External.Payment.UseCases;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment;

public class PaymentDsl : IDisposable, IAsyncDisposable
{
    private readonly IPaymentDriver _driver;
    private readonly UseCaseContext _context;
    private bool _disposed;

    public PaymentDsl(IPaymentDriver driver, UseCaseContext context)
    {
        _driver = driver;
        _context = context;
    }

    public void Dispose()
    {
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    public async ValueTask DisposeAsync()
    {
        await _driver.DisposeAsync();
        _disposed = true;
        GC.SuppressFinalize(this);
    }

    protected virtual void Dispose(bool disposing)
    {
        if (_disposed) return;
        if (disposing)
            _driver?.Dispose();
        _disposed = true;
    }

    public ReturnsApproved ReturnsApproved() => new(_driver, _context);
    public ReturnsDeclined ReturnsDeclined() => new(_driver, _context);
    public ReturnsUnavailable ReturnsUnavailable() => new(_driver, _context);
}

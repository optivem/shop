using Driver.Port.External.Carrier;
using Dsl.Core.External.Carrier.UseCases;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier;

public class CarrierDsl : IDisposable, IAsyncDisposable
{
    private readonly ICarrierDriver _driver;
    private readonly UseCaseContext _context;
    private bool _disposed;

    public CarrierDsl(ICarrierDriver driver, UseCaseContext context)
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

    public ReturnsShipmentCreated ReturnsShipmentCreated() => new(_driver, _context);
    public ReturnsUnavailable ReturnsUnavailable() => new(_driver, _context);
    public ReportsDelivered ReportsDelivered() => new(_driver, _context);
    public GetShipment GetShipment() => new(_driver, _context);
}

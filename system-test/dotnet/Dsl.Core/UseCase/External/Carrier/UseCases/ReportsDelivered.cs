using Common;
using Driver.Port.Dtos.Error;
using Driver.Port.External.Carrier;
using Dsl.Core.External.Carrier.UseCases.Base;
using Dsl.Core.Shared;
using Dsl.Core.UseCase.UseCases.Base;

namespace Dsl.Core.External.Carrier.UseCases;

/// <summary>
/// The carrier reports the shipment with this tracking number (the real one, not an alias) as delivered. It is a
/// scenario's When step, so it answers with the same kind of result as the shop's own operations.
/// </summary>
public class ReportsDelivered : BaseCarrierUseCase<MyShopUseCaseResult<VoidValue, VoidVerification>>
{
    private const string Delivered = "DELIVERED";

    private string? _trackingNumber;

    public ReportsDelivered(ICarrierDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public ReportsDelivered TrackingNumber(string? trackingNumber)
    {
        _trackingNumber = trackingNumber;
        return this;
    }

    public override async Task<MyShopUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var trackingNumber = _trackingNumber
            ?? throw new InvalidOperationException("Only a shipped order, with a tracking number, can be reported delivered");
        var result = await _driver.ReturnsShipmentStatusAsync(trackingNumber, Delivered)
            .MapErrorAsync(error => SystemError.Of(error.ToString()));

        return new MyShopUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

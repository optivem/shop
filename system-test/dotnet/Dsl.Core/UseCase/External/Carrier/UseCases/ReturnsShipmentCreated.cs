using Common;
using Driver.Port.External.Carrier;
using Dsl.Core.External.Carrier.UseCases.Base;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier.UseCases;

/// <summary>The carrier gives this order's shipment a tracking number of the scenario's own; the real carrier numbers it itself.</summary>
public class ReturnsShipmentCreated : BaseCarrierUseCase<CarrierUseCaseResult<VoidValue, VoidVerification>>
{
    private string? _orderNumberResultAlias;
    private string? _trackingNumberParamAlias;

    public ReturnsShipmentCreated(ICarrierDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public ReturnsShipmentCreated OrderNumber(string? orderNumberResultAlias)
    {
        _orderNumberResultAlias = orderNumberResultAlias;
        return this;
    }

    public ReturnsShipmentCreated TrackingNumber(string? trackingNumberParamAlias)
    {
        _trackingNumberParamAlias = trackingNumberParamAlias;
        return this;
    }

    public override async Task<CarrierUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var orderNumber = _context.GetResultValue(_orderNumberResultAlias)
            ?? throw new InvalidOperationException("The shipment needs an order number");
        var trackingNumber = _context.GetParamValue(_trackingNumberParamAlias)
            ?? throw new InvalidOperationException("The shipment needs a tracking number");

        var result = await _driver.ReturnsShipmentCreatedForAsync(orderNumber, trackingNumber);

        return new CarrierUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

using Driver.Port.External.Carrier;
using Driver.Port.External.Carrier.Dtos;
using Dsl.Core.External.Carrier.UseCases.Base;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier.UseCases;

/// <summary>The shipment with this tracking number (the real one, not an alias), as the carrier reports it now.</summary>
public class GetShipment : BaseCarrierUseCase<CarrierUseCaseResult<ShipmentResponse, ResponseVerification<ShipmentResponse>>>
{
    private string? _trackingNumber;

    public GetShipment(ICarrierDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public GetShipment TrackingNumber(string? trackingNumber)
    {
        _trackingNumber = trackingNumber;
        return this;
    }

    public override async Task<CarrierUseCaseResult<ShipmentResponse, ResponseVerification<ShipmentResponse>>> Execute()
    {
        var result = await _driver.GetShipmentAsync(_trackingNumber
            ?? throw new InvalidOperationException("Looking up a shipment needs its tracking number"));

        return new CarrierUseCaseResult<ShipmentResponse, ResponseVerification<ShipmentResponse>>(
            result,
            _context,
            (response, ctx) => new ResponseVerification<ShipmentResponse>(response, ctx));
    }
}

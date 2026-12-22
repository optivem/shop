using MyCompany.MyShop.Monolith.Core.Dtos.External;

namespace MyCompany.MyShop.Monolith.Core.Dtos;

/// <summary>Where an order's shipment is: the carrier's tracking number and the shipment status.</summary>
public class TrackOrderResponse
{
    public string TrackingNumber { get; set; } = null!;
    public CarrierShipmentStatus Status { get; set; }
}

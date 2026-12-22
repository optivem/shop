using MyCompany.MyShop.Backend.Core.Dtos.External;

namespace MyCompany.MyShop.Backend.Core.Dtos;

/// <summary>Where an order's shipment is: the carrier's tracking number and the shipment status.</summary>
public class TrackOrderResponse
{
    public string TrackingNumber { get; set; } = null!;
    public CarrierShipmentStatus Status { get; set; }
}

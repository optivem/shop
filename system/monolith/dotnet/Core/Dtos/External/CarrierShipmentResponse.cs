namespace MyCompany.MyShop.Monolith.Core.Dtos.External;

/// <summary>A shipment as the carrier reports it: its tracking number, the order it carries, and its status.</summary>
public class CarrierShipmentResponse
{
    public string? TrackingNumber { get; set; }
    public string? OrderNumber { get; set; }
    public CarrierShipmentStatus? Status { get; set; }
}

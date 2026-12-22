namespace MyCompany.MyShop.Monolith.Core.Dtos.External;

/// <summary>What the carrier is asked to ship: the order, by its number.</summary>
public class CarrierShipmentRequest
{
    public string OrderNumber { get; set; } = null!;
}

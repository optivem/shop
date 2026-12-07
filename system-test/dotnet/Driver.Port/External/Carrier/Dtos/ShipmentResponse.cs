namespace Driver.Port.External.Carrier.Dtos;

public class ShipmentResponse
{
    public required string TrackingNumber { get; set; }
    public string? OrderNumber { get; set; }

    /// <summary>IN_TRANSIT or DELIVERED.</summary>
    public required string Status { get; set; }
}

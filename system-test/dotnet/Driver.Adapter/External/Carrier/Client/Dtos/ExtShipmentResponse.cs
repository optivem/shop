namespace Driver.Adapter.External.Carrier.Client.Dtos;

public class ExtShipmentResponse
{
    public required string TrackingNumber { get; set; }
    public string? OrderNumber { get; set; }
    public required string Status { get; set; }
}

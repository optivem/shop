namespace Driver.Adapter.External.Payment.Client.Dtos;

public class ExtPayResponse
{
    public required string Status { get; set; }
    public string? PaymentReference { get; set; }
    public decimal Amount { get; set; }
    public string? Reason { get; set; }
}

namespace Driver.Adapter.External.Payment.Client.Dtos;

public class ExtPayRequest
{
    public decimal Amount { get; set; }
    public string? PaymentToken { get; set; }
}

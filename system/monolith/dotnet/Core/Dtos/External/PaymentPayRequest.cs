namespace MyCompany.MyShop.Monolith.Core.Dtos.External;

/// <summary>What the payment provider is asked to take: the amount and the token the customer pays with.</summary>
public class PaymentPayRequest
{
    public decimal Amount { get; set; }
    public string PaymentToken { get; set; } = null!;
}

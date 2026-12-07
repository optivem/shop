namespace Driver.Port.External.Payment.Dtos;

public class PayRequest
{
    public decimal Amount { get; set; }

    /// <summary>What the customer pays with. The simulator picks its outcome from it: tok_declined and tok_unavailable, anything else is approved.</summary>
    public string? PaymentToken { get; set; }
}

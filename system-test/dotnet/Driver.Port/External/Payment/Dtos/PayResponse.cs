namespace Driver.Port.External.Payment.Dtos;

public class PayResponse
{
    /// <summary>APPROVED or DECLINED.</summary>
    public required string Status { get; set; }

    public string? PaymentReference { get; set; }

    public decimal Amount { get; set; }
}

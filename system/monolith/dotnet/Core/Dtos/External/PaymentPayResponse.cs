namespace MyCompany.MyShop.Monolith.Core.Dtos.External;

/// <summary>The payment provider's answer: APPROVED with a payment reference, or DECLINED with a reason.</summary>
public class PaymentPayResponse
{
    public const string Approved = "APPROVED";

    public string? Status { get; set; }
    public string? PaymentReference { get; set; }
    public decimal? Amount { get; set; }
    public string? Reason { get; set; }

    public bool IsApproved => Status == Approved;
}

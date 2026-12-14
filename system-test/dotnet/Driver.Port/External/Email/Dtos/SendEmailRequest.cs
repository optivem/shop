namespace Driver.Port.External.Email.Dtos;

public class SendEmailRequest
{
    public string? To { get; set; }

    /// <summary>ORDER_PLACED, ORDER_CANCELLED or ORDER_DELIVERED.</summary>
    public string? Type { get; set; }

    public string? OrderNumber { get; set; }
}

namespace Driver.Port.External.Email.Dtos;

public class EmailResponse
{
    public required string Id { get; set; }
    public string? To { get; set; }
    public string? Type { get; set; }
    public string? OrderNumber { get; set; }

    /// <summary>SENT once the email service has recorded the message.</summary>
    public string? Status { get; set; }
}

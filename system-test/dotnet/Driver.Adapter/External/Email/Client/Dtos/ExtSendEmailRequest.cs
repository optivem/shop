namespace Driver.Adapter.External.Email.Client.Dtos;

public class ExtSendEmailRequest
{
    public string? To { get; set; }
    public string? Type { get; set; }
    public string? OrderNumber { get; set; }
}

namespace Driver.Adapter.External.Email.Client.Dtos;

public class ExtEmailResponse
{
    public required string Id { get; set; }
    public string? To { get; set; }
    public string? Type { get; set; }
    public string? OrderNumber { get; set; }
    public string? Status { get; set; }
}

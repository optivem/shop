namespace Driver.Port.External.Email.Dtos.Error;

public class EmailErrorResponse
{
    public string? Message { get; set; }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

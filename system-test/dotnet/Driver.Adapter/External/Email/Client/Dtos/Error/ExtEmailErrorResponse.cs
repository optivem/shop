namespace Driver.Adapter.External.Email.Client.Dtos.Error;

public class ExtEmailErrorResponse
{
    public string? Message { get; set; }

    public static ExtEmailErrorResponse From(string message)
    {
        return new ExtEmailErrorResponse
        {
            Message = message
        };
    }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

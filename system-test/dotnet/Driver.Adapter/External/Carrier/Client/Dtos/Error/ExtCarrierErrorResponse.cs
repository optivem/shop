namespace Driver.Adapter.External.Carrier.Client.Dtos.Error;

public class ExtCarrierErrorResponse
{
    public string? Message { get; set; }

    public static ExtCarrierErrorResponse From(string message)
    {
        return new ExtCarrierErrorResponse
        {
            Message = message
        };
    }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

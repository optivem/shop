namespace Driver.Port.External.Carrier.Dtos.Error;

public class CarrierErrorResponse
{
    public string? Message { get; set; }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

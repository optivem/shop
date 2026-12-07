namespace Driver.Port.External.Payment.Dtos.Error;

public class PaymentErrorResponse
{
    public string? Message { get; set; }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

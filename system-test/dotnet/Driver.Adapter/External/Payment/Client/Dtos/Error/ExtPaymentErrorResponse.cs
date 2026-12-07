namespace Driver.Adapter.External.Payment.Client.Dtos.Error;

public class ExtPaymentErrorResponse
{
    public string? Message { get; set; }

    public static ExtPaymentErrorResponse From(string message)
    {
        return new ExtPaymentErrorResponse
        {
            Message = message
        };
    }

    public override string ToString()
    {
        return Message ?? string.Empty;
    }
}

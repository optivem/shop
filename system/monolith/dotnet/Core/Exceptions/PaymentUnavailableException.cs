namespace MyCompany.MyShop.Monolith.Core.Exceptions;

/// <summary>
/// The payment provider could not answer: it is unreachable, timed out, or returned an error status.
/// A declined payment is not this; that is an answer.
/// </summary>
public class PaymentUnavailableException : System.Exception
{
    public PaymentUnavailableException(string message) : base(message)
    {
    }

    public PaymentUnavailableException(string message, System.Exception innerException) : base(message, innerException)
    {
    }
}

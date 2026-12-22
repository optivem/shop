namespace MyCompany.MyShop.Monolith.Core.Exceptions;

/// <summary>What the carrier was asked for.</summary>
public enum CarrierOperation
{
    Shipping,
    Tracking
}

/// <summary>
/// The carrier could not answer: it is unreachable, timed out, or returned an error status or an answer that
/// cannot be used. The operation says what it was asked for, which decides what the client is told.
/// </summary>
public class CarrierUnavailableException : System.Exception
{
    public CarrierUnavailableException(CarrierOperation operation, string message) : base(message)
    {
        Operation = operation;
    }

    public CarrierUnavailableException(CarrierOperation operation, string message, System.Exception innerException)
        : base(message, innerException)
    {
        Operation = operation;
    }

    public CarrierOperation Operation { get; }
}

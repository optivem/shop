using Dsl.Port.When.Steps.Base;

namespace Dsl.Port.When.Steps;

public interface IWhenShipOrder : IWhenStep
{
    IWhenShipOrder WithOrderNumber(string? orderNumber);

    /// <summary>The carrier is unavailable when the admin ships the order.</summary>
    IWhenShipOrder WithCarrierUnavailable();
}

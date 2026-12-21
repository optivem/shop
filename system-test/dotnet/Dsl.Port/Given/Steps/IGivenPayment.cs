using Dsl.Port.Given.Steps.Base;

namespace Dsl.Port.Given.Steps;

public interface IGivenPayment : IGivenStep
{
    /// <summary>The Payment provider approves the payment, with this payment reference.</summary>
    IGivenPayment Approves(string paymentReference);

    /// <summary>The Payment provider declines the payment.</summary>
    IGivenPayment Declines();

    /// <summary>The Payment provider can't be reached.</summary>
    IGivenPayment Unavailable();
}

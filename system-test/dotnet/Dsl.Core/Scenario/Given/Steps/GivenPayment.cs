using Dsl.Port.Given.Steps;

namespace Dsl.Core.Scenario.Given;

/// <summary>
/// The Payment provider's answer to every payment of the scenario: approved with a reference, declined, or
/// unavailable. It is staged after the other givens, so orders placed as givens are still paid.
/// </summary>
public class GivenPayment : BaseGiven, IGivenPayment
{
    private enum Outcome { Approved, Declined, Unavailable }

    private Outcome? _outcome;
    private string? _paymentReference;

    public GivenPayment(GivenStage givenClause) : base(givenClause)
    {
    }

    public GivenPayment Approves(string paymentReference)
    {
        _outcome = Outcome.Approved;
        _paymentReference = paymentReference;
        return this;
    }

    IGivenPayment IGivenPayment.Approves(string paymentReference) => Approves(paymentReference);

    public GivenPayment Declines()
    {
        _outcome = Outcome.Declined;
        return this;
    }

    IGivenPayment IGivenPayment.Declines() => Declines();

    public GivenPayment Unavailable()
    {
        _outcome = Outcome.Unavailable;
        return this;
    }

    IGivenPayment IGivenPayment.Unavailable() => Unavailable();

    internal override async Task Execute(UseCaseDsl app)
    {
        switch (_outcome)
        {
            case Outcome.Approved:
                (await app.Payment().ReturnsApproved()
                    .PaymentReference(_paymentReference)
                    .Execute())
                    .ShouldSucceed();
                break;
            case Outcome.Declined:
                (await app.Payment().ReturnsDeclined()
                    .Execute())
                    .ShouldSucceed();
                break;
            case Outcome.Unavailable:
                (await app.Payment().ReturnsUnavailable()
                    .Execute())
                    .ShouldSucceed();
                break;
        }
    }
}

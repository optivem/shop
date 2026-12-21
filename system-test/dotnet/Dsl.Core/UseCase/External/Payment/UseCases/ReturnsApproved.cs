using Driver.Port.External.Payment;
using Dsl.Core.External.Payment.UseCases.Base;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment.UseCases;

/// <summary>The Payment provider approves every payment, with this payment reference.</summary>
public class ReturnsApproved : BasePaymentUseCase<VoidValue, VoidVerification>
{
    private string? paymentReference;

    public ReturnsApproved(IPaymentDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public ReturnsApproved PaymentReference(string? paymentReference)
    {
        this.paymentReference = paymentReference;
        return this;
    }

    public override async Task<PaymentUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var result = await _driver.ReturnsApprovedAsync(paymentReference
            ?? throw new InvalidOperationException("The approved payment needs a payment reference"));

        return new PaymentUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

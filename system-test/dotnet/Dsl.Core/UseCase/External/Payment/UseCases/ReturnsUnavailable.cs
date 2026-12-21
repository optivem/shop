using Driver.Port.External.Payment;
using Dsl.Core.External.Payment.UseCases.Base;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment.UseCases;

/// <summary>Takes the Payment provider down: every payment fails, so the system cannot take payment.</summary>
public class ReturnsUnavailable : BasePaymentUseCase<VoidValue, VoidVerification>
{
    public ReturnsUnavailable(IPaymentDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public override async Task<PaymentUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var result = await _driver.ReturnsUnavailableAsync();

        return new PaymentUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

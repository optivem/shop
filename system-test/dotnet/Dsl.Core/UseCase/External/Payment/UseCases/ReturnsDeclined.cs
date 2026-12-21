using Driver.Port.External.Payment;
using Dsl.Core.External.Payment.UseCases.Base;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment.UseCases;

/// <summary>The Payment provider declines every payment: an answer, not an outage.</summary>
public class ReturnsDeclined : BasePaymentUseCase<VoidValue, VoidVerification>
{
    public ReturnsDeclined(IPaymentDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public override async Task<PaymentUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var result = await _driver.ReturnsDeclinedAsync();

        return new PaymentUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

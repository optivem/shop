using Driver.Port.External.Payment;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Payment.UseCases.Base;

public abstract class BasePaymentUseCase<TResponse, TVerification>
    where TVerification : ResponseVerification<TResponse>
{
    protected readonly IPaymentDriver _driver;
    protected readonly UseCaseContext _context;

    protected BasePaymentUseCase(IPaymentDriver driver, UseCaseContext context)
    {
        _driver = driver;
        _context = context;
    }

    public abstract Task<PaymentUseCaseResult<TResponse, TVerification>> Execute();
}

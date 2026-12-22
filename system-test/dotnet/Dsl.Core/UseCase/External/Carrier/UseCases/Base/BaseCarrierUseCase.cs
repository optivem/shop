using Driver.Port.External.Carrier;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier.UseCases.Base;

public abstract class BaseCarrierUseCase<TResult>
{
    protected readonly ICarrierDriver _driver;
    protected readonly UseCaseContext _context;

    protected BaseCarrierUseCase(ICarrierDriver driver, UseCaseContext context)
    {
        _driver = driver;
        _context = context;
    }

    public abstract Task<TResult> Execute();
}

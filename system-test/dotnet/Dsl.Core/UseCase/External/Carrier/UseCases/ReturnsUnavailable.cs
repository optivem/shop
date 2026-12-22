using Common;
using Driver.Port.External.Carrier;
using Dsl.Core.External.Carrier.UseCases.Base;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier.UseCases;

public class ReturnsUnavailable : BaseCarrierUseCase<CarrierUseCaseResult<VoidValue, VoidVerification>>
{
    public ReturnsUnavailable(ICarrierDriver driver, UseCaseContext context)
        : base(driver, context)
    {
    }

    public override async Task<CarrierUseCaseResult<VoidValue, VoidVerification>> Execute()
    {
        var result = await _driver.ReturnsUnavailableAsync();

        return new CarrierUseCaseResult<VoidValue, VoidVerification>(
            result,
            _context,
            (response, ctx) => new VoidVerification(response, ctx));
    }
}

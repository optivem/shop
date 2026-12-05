using Driver.Port.External.Erp.Dtos;
using Dsl.Core.External.Erp.UseCases;
using Dsl.Core.External.Erp.UseCases.Base;
using Dsl.Port.Then.Steps;

namespace Dsl.Core.Scenario.Then.Steps;

public class ThenErp : BaseThenLookup<ErpUseCaseResult<GetProductsResponse, GetProductsVerification>>, IThenErp
{
    public ThenErp(UseCaseDsl app, Func<Task> prelude)
        : base(app, prelude)
    {
    }

    protected override async Task<ErpUseCaseResult<GetProductsResponse, GetProductsVerification>> Fetch()
    {
        return await _app.Erp().GetProducts().Execute();
    }

    public IThenErp IsUnavailable()
    {
        AddVerification(result => result.ShouldFail());
        return this;
    }
}

using Dsl.Core.Scenario.When.Steps.Base;
using Dsl.Port.When.Steps;
using Dsl.Core.Shared;
using Common;
using Driver.Adapter;
using Optivem.Testing;
using static Dsl.Core.Scenario.ScenarioDefaults;

namespace Dsl.Core.Scenario.When.Steps;

public class WhenCarrierReportsDelivery : BaseWhen<VoidValue, VoidVerification>, IWhenCarrierReportsDelivery
{
    private string? _orderNumber;

    public WhenCarrierReportsDelivery(UseCaseDsl app, ScenarioDsl scenario, Func<Task> ensureGiven) : base(app, scenario, ensureGiven)
    {
        WithOrderNumber(DefaultOrderNumber);
    }

    public WhenCarrierReportsDelivery WithOrderNumber(string? orderNumber)
    {
        _orderNumber = orderNumber;
        return this;
    }

    IWhenCarrierReportsDelivery IWhenCarrierReportsDelivery.WithOrderNumber(string? orderNumber) => WithOrderNumber(orderNumber);

    protected override async Task<ExecutionResult<VoidValue, VoidVerification>> Execute(UseCaseDsl app)
    {
        // The admin's view, on the API: it can read any customer's order, and only the API shows the tracking number.
        var order = await app.ActingAsAsync(await app.AdminAsync(), async () =>
        {
            var shop = await app.ApiMyShop();
            var viewed = await shop.ViewOrder().OrderNumber(_orderNumber).Execute();
            return viewed.SuccessResponse();
        });

        var result = await app.Carrier().ReportsDelivered()
            .TrackingNumber(order.TrackingNumber)
            .Execute();

        return new ExecutionResultBuilder<VoidValue, VoidVerification>(result)
            .OrderNumber(_orderNumber)
            .Build();
    }
}

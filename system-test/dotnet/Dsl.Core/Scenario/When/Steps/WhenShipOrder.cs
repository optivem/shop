using Dsl.Core.Scenario.When.Steps.Base;
using Dsl.Port.When.Steps;
using Dsl.Core.Shared;
using Common;
using Driver.Adapter;
using Optivem.Testing;
using static Dsl.Core.Scenario.ScenarioDefaults;
using Dsl.Port;

namespace Dsl.Core.Scenario.When.Steps;

public class ShipOrder : BaseWhen<VoidValue, VoidVerification>, IWhenShipOrder
{
    private string? _orderNumber;

    public ShipOrder(UseCaseDsl app, ScenarioDsl scenario, Func<Task> ensureGiven) : base(app, scenario, ensureGiven)
    {
        WithOrderNumber(DefaultOrderNumber);
    }

    public ShipOrder WithOrderNumber(string? orderNumber)
    {
        _orderNumber = orderNumber;
        return this;
    }

    IWhenShipOrder IWhenShipOrder.WithOrderNumber(string? orderNumber) => WithOrderNumber(orderNumber);

    protected override async Task<ExecutionResult<VoidValue, VoidVerification>> Execute(UseCaseDsl app)
    {
        (await app.Carrier().ReturnsShipmentCreated()
            .OrderNumber(_orderNumber)
            .TrackingNumber($"{DefaultTrackingNumber}-{_orderNumber}")
            .Execute())
            .ShouldSucceed();

        var shop = await app.MyShop(ChannelMode.Dynamic, Channel);
        var result = await shop.ShipOrder()
            .OrderNumber(_orderNumber)
            .Execute();

        return new ExecutionResultBuilder<VoidValue, VoidVerification>(result)
            .OrderNumber(_orderNumber)
            .Build();
    }
}

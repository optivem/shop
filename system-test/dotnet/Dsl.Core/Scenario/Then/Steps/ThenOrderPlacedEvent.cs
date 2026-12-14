using System.Runtime.CompilerServices;
using Driver.Port.Events;
using Dsl.Port.Then.Steps;
using Shouldly;

namespace Dsl.Core.Scenario.Then.Steps;

/// <summary>
/// Deferred check of the OrderPlaced event: records assertions, then on await runs the prelude, waits for the event
/// of the order on the order-placed topic, and verifies it.
/// </summary>
public class ThenOrderPlacedEvent : IThenOrderPlacedEvent
{
    // The relay polls the outbox every 2s and retries a failed send with backoff; 30s leaves room for both.
    internal static readonly TimeSpan Timeout = TimeSpan.FromSeconds(30);

    private readonly UseCaseDsl _app;
    private readonly Func<Task<string>> _orderNumberFactory;
    private readonly Func<Task> _prelude;
    private readonly List<Action<string, OrderPlacedEvent?>> _verifications = [];

    public ThenOrderPlacedEvent(UseCaseDsl app, Func<Task<string>> orderNumberFactory, Func<Task> prelude)
    {
        _app = app;
        _orderNumberFactory = orderNumberFactory;
        _prelude = prelude;
    }

    public IThenOrderPlacedEvent IsPublished()
    {
        _verifications.Add((orderNumber, orderPlaced) =>
        {
            orderPlaced.ShouldNotBeNull($"OrderPlaced event for order {orderNumber} on the order-placed topic within {Timeout}");
            orderPlaced.EventType.ShouldBe("OrderPlaced");
            orderPlaced.OrderNumber.ShouldBe(orderNumber);
        });
        return this;
    }

    public TaskAwaiter GetAwaiter() => Execute().GetAwaiter();

    private async Task Execute()
    {
        await _prelude();
        // The event is keyed by the order number shop assigned, not by the scenario's alias for the order.
        var orderNumberAlias = await _orderNumberFactory();
        var orderNumber = _app.ResultValue(orderNumberAlias) ?? orderNumberAlias;
        var orderPlaced = await _app.OrderPlacedEvents().AwaitOrderPlacedAsync(orderNumber, Timeout);
        foreach (var verification in _verifications)
        {
            verification(orderNumber, orderPlaced);
        }
    }
}

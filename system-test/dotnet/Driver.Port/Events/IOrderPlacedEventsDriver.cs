namespace Driver.Port.Events;

/// <summary>Reads the OrderPlaced events shop publishes, as a consumer of the <c>order-placed</c> topic would.</summary>
public interface IOrderPlacedEventsDriver : IAsyncDisposable
{
    /// <summary>Waits up to <paramref name="timeout"/> for the OrderPlaced event of this order; null when none arrived in time.</summary>
    Task<OrderPlacedEvent?> AwaitOrderPlacedAsync(string orderNumber, TimeSpan timeout);
}

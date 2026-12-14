namespace Driver.Port.Events;

/// <summary>An OrderPlaced event as shop publishes it on the <c>order-placed</c> topic (docs/events/order-placed.md).</summary>
public sealed record OrderPlacedEvent(string? EventId, string? EventType, string? OccurredAt, string? OrderNumber);

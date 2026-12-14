namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// Consumes one event type from the outbox. The relay delivers at least once, so <see cref="HandleAsync"/> must be
/// idempotent on <see cref="OutboxEvent.Id"/>: a redelivered event has to change nothing for its consumers.
/// </summary>
public interface IOutboxEventHandler
{
    string EventType { get; }

    Task HandleAsync(OutboxEvent outboxEvent, CancellationToken cancellationToken);
}

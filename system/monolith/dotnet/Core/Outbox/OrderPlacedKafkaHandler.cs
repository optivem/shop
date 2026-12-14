using System.Globalization;
using System.Text;
using System.Text.Json;
using Confluent.Kafka;

namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// Publishes <see cref="OrderPlaced"/> to the <c>order-placed</c> Kafka topic in the documented shape
/// (docs/events/order-placed.md): the order number is the message key, the value is
/// <c>{eventId, eventType, occurredAt, orderNumber}</c> as JSON. The outbox event id is the <c>eventId</c>, so a
/// redelivered event keeps its id and consumers deduplicate on it.
///
/// The send waits for the broker's acknowledgement: a failure throws, so the relay leaves the event unsent and
/// retries it. Registered only when a broker is configured (see <see cref="OutboxServiceCollectionExtensions"/>).
/// </summary>
public sealed class OrderPlacedKafkaHandler : IOutboxEventHandler
{
    public const string Topic = "order-placed";
    public const string ContentTypeHeader = "Content-Type";
    public const string ContentType = "application/json";
    private const string OccurredAtFormat = "yyyy-MM-dd'T'HH:mm:ss.FFFFFFF'Z'";

    private static readonly JsonSerializerOptions MessageJson = new(JsonSerializerDefaults.Web);

    private readonly IProducer<string, string> _producer;
    private readonly TimeSpan _sendTimeout;

    public OrderPlacedKafkaHandler(IProducer<string, string> producer, TimeSpan sendTimeout)
    {
        _producer = producer;
        _sendTimeout = sendTimeout;
    }

    public string EventType => OrderPlaced.EventType;

    public async Task HandleAsync(OutboxEvent outboxEvent, CancellationToken cancellationToken)
    {
        var message = ToMessage(outboxEvent);
        using var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
        timeout.CancelAfter(_sendTimeout);
        try
        {
            await _producer.ProduceAsync(Topic, message, timeout.Token);
        }
        catch (Exception e) when (e is KafkaException or OperationCanceledException && !cancellationToken.IsCancellationRequested)
        {
            throw new InvalidOperationException($"Could not publish {OrderPlaced.EventType} {outboxEvent.Id} to {Topic}", e);
        }
    }

    /// <summary>The Kafka message of one OrderPlaced outbox event.</summary>
    public static Message<string, string> ToMessage(OutboxEvent outboxEvent)
    {
        var placed = outboxEvent.ReadPayload<OrderPlaced>();
        var value = new OrderPlacedMessage(
            outboxEvent.Id.ToString(),
            OrderPlaced.EventType,
            FormatOccurredAt(placed.PlacedAt),
            placed.OrderNumber);
        return new Message<string, string>
        {
            Key = placed.OrderNumber,
            Value = JsonSerializer.Serialize(value, MessageJson),
            Headers = new Headers { { ContentTypeHeader, Encoding.UTF8.GetBytes(ContentType) } }
        };
    }

    /// <summary>ISO-8601 in UTC, e.g. 2026-12-10T09:30:00Z; a time without a zone is taken as UTC.</summary>
    public static string FormatOccurredAt(DateTime placedAt)
    {
        var utc = placedAt.Kind == DateTimeKind.Unspecified
            ? DateTime.SpecifyKind(placedAt, DateTimeKind.Utc)
            : placedAt.ToUniversalTime();
        return utc.ToString(OccurredAtFormat, CultureInfo.InvariantCulture);
    }

    /// <summary>The message value, in the field order of docs/events/order-placed.md.</summary>
    public sealed record OrderPlacedMessage(string EventId, string EventType, string OccurredAt, string OrderNumber);
}

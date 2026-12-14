using System.ComponentModel.DataAnnotations;
using System.ComponentModel.DataAnnotations.Schema;
using System.Text.Json;

namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// One <c>outbox</c> row (transactional outbox): an event written in the same transaction as the change it reports,
/// so the event exists if and only if the change does. <see cref="Id"/> is the event id (consumers deduplicate on it);
/// <see cref="Payload"/> is the event body as JSON; <see cref="Attempts"/> counts the failed deliveries so far.
/// </summary>
[Table("outbox")]
public class OutboxEvent
{
    private static readonly JsonSerializerOptions PayloadJson = new(JsonSerializerDefaults.Web);

    [Key]
    [Column("id")]
    public Guid Id { get; set; }

    [Required]
    [MaxLength(100)]
    [Column("aggregate_type")]
    public string AggregateType { get; set; } = null!;

    [Required]
    [MaxLength(255)]
    [Column("aggregate_id")]
    public string AggregateId { get; set; } = null!;

    [Required]
    [MaxLength(100)]
    [Column("event_type")]
    public string EventType { get; set; } = null!;

    [Required]
    [Column("payload")]
    public string Payload { get; set; } = null!;

    [Column("created_at")]
    public DateTime CreatedAt { get; set; }

    [Column("sent_at")]
    public DateTime? SentAt { get; set; }

    [Column("attempts")]
    public int Attempts { get; set; }

    [Column("next_attempt_at")]
    public DateTime NextAttemptAt { get; set; }

    [Column("last_error")]
    public string? LastError { get; set; }

    /// <summary>A new, unsent event, due at once, with a fresh event id.</summary>
    public static OutboxEvent Create(string aggregateType, string aggregateId, string eventType, object payload, DateTime now)
    {
        return new OutboxEvent
        {
            Id = Guid.NewGuid(),
            AggregateType = aggregateType,
            AggregateId = aggregateId,
            EventType = eventType,
            Payload = JsonSerializer.Serialize(payload, payload.GetType(), PayloadJson),
            CreatedAt = now,
            Attempts = 0,
            NextAttemptAt = now
        };
    }

    public T ReadPayload<T>()
    {
        try
        {
            return JsonSerializer.Deserialize<T>(Payload, PayloadJson)
                ?? throw new InvalidOperationException($"Empty {EventType} payload");
        }
        catch (JsonException e)
        {
            throw new InvalidOperationException($"Unreadable {EventType} payload", e);
        }
    }
}

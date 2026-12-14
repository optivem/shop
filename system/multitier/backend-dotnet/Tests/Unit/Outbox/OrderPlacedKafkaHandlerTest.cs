using System.Text;
using System.Text.Json;
using MyCompany.MyShop.Backend.Core.Outbox;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit.Outbox;

public class OrderPlacedKafkaHandlerTest
{
    private static readonly DateTime PlacedAt = new(2026, 12, 10, 9, 30, 0, DateTimeKind.Utc);

    [Fact]
    public void ToMessage_KeysTheMessageByOrderNumberWithTheDocumentedValue()
    {
        var outboxEvent = OutboxEvent.Create(OrderPlaced.AggregateType, "ORD-1001", OrderPlaced.EventType,
            new OrderPlaced("ORD-1001", "BOOK-123", 2, 22.00m, PlacedAt), PlacedAt);

        var message = OrderPlacedKafkaHandler.ToMessage(outboxEvent);

        Assert.Equal("ORD-1001", message.Key);
        Assert.Equal(
            $"{{\"eventId\":\"{outboxEvent.Id}\",\"eventType\":\"OrderPlaced\",\"occurredAt\":\"2026-12-10T09:30:00Z\",\"orderNumber\":\"ORD-1001\"}}",
            message.Value);
        var header = Assert.Single(message.Headers);
        Assert.Equal(OrderPlacedKafkaHandler.ContentTypeHeader, header.Key);
        Assert.Equal(OrderPlacedKafkaHandler.ContentType, Encoding.UTF8.GetString(header.GetValueBytes()));
    }

    [Fact]
    public void ToMessage_KeepsTheEventIdOnRedelivery()
    {
        var outboxEvent = OutboxEvent.Create(OrderPlaced.AggregateType, "ORD-1", OrderPlaced.EventType,
            new OrderPlaced("ORD-1", "SKU", 1, 1.00m, PlacedAt), PlacedAt);

        var first = JsonDocument.Parse(OrderPlacedKafkaHandler.ToMessage(outboxEvent).Value);
        var second = JsonDocument.Parse(OrderPlacedKafkaHandler.ToMessage(outboxEvent).Value);

        Assert.Equal(first.RootElement.GetProperty("eventId").GetString(), second.RootElement.GetProperty("eventId").GetString());
    }

    [Theory]
    [InlineData(0, "2026-12-10T09:30:00Z")]
    [InlineData(1234567, "2026-12-10T09:30:00.1234567Z")]
    public void FormatOccurredAt_WritesIso8601InUtc(long extraTicks, string expected)
    {
        Assert.Equal(expected, OrderPlacedKafkaHandler.FormatOccurredAt(PlacedAt.AddTicks(extraTicks)));
    }

    [Fact]
    public void FormatOccurredAt_TakesATimeWithoutAZoneAsUtc()
    {
        var unspecified = DateTime.SpecifyKind(PlacedAt, DateTimeKind.Unspecified);

        Assert.Equal("2026-12-10T09:30:00Z", OrderPlacedKafkaHandler.FormatOccurredAt(unspecified));
    }
}

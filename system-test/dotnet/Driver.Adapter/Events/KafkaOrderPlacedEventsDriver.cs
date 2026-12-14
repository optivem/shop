using System.Text.Json;
using Confluent.Kafka;
using Driver.Port.Events;

namespace Driver.Adapter.Events;

/// <summary>
/// Consumes <c>order-placed</c> straight from the stack's Kafka broker (its EXTERNAL listener on the host).
/// Each wait reads the topic from the start with a fresh consumer group and matches on the message key, which is
/// the order number, so it finds the event whether it was published before or during the wait.
/// </summary>
public sealed class KafkaOrderPlacedEventsDriver : IOrderPlacedEventsDriver
{
    public const string Topic = "order-placed";
    private static readonly TimeSpan PollInterval = TimeSpan.FromMilliseconds(500);
    private static readonly JsonSerializerOptions Json = new(JsonSerializerDefaults.Web);

    private readonly string _bootstrapServers;

    public KafkaOrderPlacedEventsDriver(string bootstrapServers)
    {
        _bootstrapServers = bootstrapServers;
    }

    public Task<OrderPlacedEvent?> AwaitOrderPlacedAsync(string orderNumber, TimeSpan timeout)
    {
        // Consume blocks, so the wait runs off the test's thread.
        return Task.Run(() => AwaitOrderPlaced(orderNumber, timeout));
    }

    private OrderPlacedEvent? AwaitOrderPlaced(string orderNumber, TimeSpan timeout)
    {
        var config = new ConsumerConfig
        {
            BootstrapServers = _bootstrapServers,
            GroupId = "system-test-" + Guid.NewGuid(),
            AutoOffsetReset = AutoOffsetReset.Earliest,
            EnableAutoCommit = false,
        };
        using var consumer = new ConsumerBuilder<string, string>(config).Build();
        consumer.Subscribe(Topic);
        try
        {
            var deadline = DateTime.UtcNow + timeout;
            while (DateTime.UtcNow < deadline)
            {
                var message = Consume(consumer);
                if (message != null && orderNumber == message.Key)
                {
                    return Read(message.Value);
                }
            }
            return null;
        }
        finally
        {
            consumer.Close();
        }
    }

    private static Message<string, string>? Consume(IConsumer<string, string> consumer)
    {
        try
        {
            return consumer.Consume(PollInterval)?.Message;
        }
        catch (ConsumeException e) when (e.Error.Code == ErrorCode.UnknownTopicOrPart)
        {
            // The topic appears with the first event published to it; keep waiting.
            Thread.Sleep(PollInterval);
            return null;
        }
    }

    private static OrderPlacedEvent Read(string value)
    {
        try
        {
            return JsonSerializer.Deserialize<OrderPlacedEvent>(value, Json)
                ?? throw new InvalidOperationException("Empty OrderPlaced message");
        }
        catch (JsonException e)
        {
            throw new InvalidOperationException("Unreadable OrderPlaced message: " + value, e);
        }
    }

    public ValueTask DisposeAsync()
    {
        // Each wait opens and closes its own consumer.
        return ValueTask.CompletedTask;
    }
}

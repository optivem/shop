using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Backend.Core.Outbox;
using MyCompany.MyShop.Backend.Data;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit.Outbox;

public class OutboxRelayTest : IDisposable
{
    private static readonly DateTime Now = new(2026, 12, 10, 9, 30, 0, DateTimeKind.Utc);

    private readonly ServiceProvider _services;
    private readonly OutboxRelaySettings _settings = new() { MaxAttempts = 3 };

    public OutboxRelayTest()
    {
        var database = $"outbox-{Guid.NewGuid()}";
        _services = new ServiceCollection()
            .AddDbContext<AppDbContext>(options => options.UseInMemoryDatabase(database)
                .ConfigureWarnings(w => w.Ignore(InMemoryEventId.TransactionIgnoredWarning)))
            .BuildServiceProvider();
    }

    public void Dispose()
    {
        _services.Dispose();
        GC.SuppressFinalize(this);
    }

    [Fact]
    public async Task RelayBatch_DeliversADueEventToItsHandlerAndMarksItSent()
    {
        var outboxEvent = await AddAsync(OrderPlacedEvent("ORD-1"));
        var handler = new RecordingHandler();

        var claimed = await Relay(handler).RelayBatchAsync(CancellationToken.None);

        Assert.Equal(1, claimed);
        Assert.Equal([outboxEvent.Id], handler.Handled);
        var stored = await FindAsync(outboxEvent.Id);
        Assert.Equal(Now, stored.SentAt);
        Assert.Equal(0, stored.Attempts);
    }

    [Fact]
    public async Task RelayBatch_LeavesAFailedEventUnsentWithABackedOffRetry()
    {
        var outboxEvent = await AddAsync(OrderPlacedEvent("ORD-1"));

        await Relay(new RecordingHandler(fail: true)).RelayBatchAsync(CancellationToken.None);

        var stored = await FindAsync(outboxEvent.Id);
        Assert.Null(stored.SentAt);
        Assert.Equal(1, stored.Attempts);
        Assert.Equal(Now + _settings.InitialBackoff, stored.NextAttemptAt);
        Assert.Contains("broker down", stored.LastError);
    }

    [Fact]
    public async Task RelayBatch_FailsAnEventWithNoHandlerForItsType()
    {
        var outboxEvent = await AddAsync(OutboxEvent.Create("Order", "ORD-1", "SomethingElse", new { }, Now));

        await Relay(new RecordingHandler()).RelayBatchAsync(CancellationToken.None);

        var stored = await FindAsync(outboxEvent.Id);
        Assert.Null(stored.SentAt);
        Assert.Contains("No outbox handler for event type SomethingElse", stored.LastError);
    }

    [Fact]
    public async Task RelayBatch_SkipsEventsThatAreNotDueSentOrOutOfAttempts()
    {
        var notDue = OrderPlacedEvent("ORD-1");
        notDue.NextAttemptAt = Now.AddSeconds(1);
        var sent = OrderPlacedEvent("ORD-2");
        sent.SentAt = Now;
        var exhausted = OrderPlacedEvent("ORD-3");
        exhausted.Attempts = _settings.MaxAttempts;
        await AddAsync(notDue, sent, exhausted);
        var handler = new RecordingHandler();

        var claimed = await Relay(handler).RelayBatchAsync(CancellationToken.None);

        Assert.Equal(0, claimed);
        Assert.Empty(handler.Handled);
    }

    [Theory]
    [InlineData(1, 1000)]
    [InlineData(2, 2000)]
    [InlineData(3, 4000)]
    public void Backoff_GrowsByTheMultiplierPerFailedAttempt(int attempts, int expectedMilliseconds)
    {
        Assert.Equal(TimeSpan.FromMilliseconds(expectedMilliseconds), new OutboxRelaySettings().Backoff(attempts));
    }

    private OutboxRelay Relay(IOutboxEventHandler handler) =>
        new(_services.GetRequiredService<IServiceScopeFactory>(), [handler], _settings, new FixedTimeProvider(Now),
            NullLogger<OutboxRelay>.Instance);

    private static OutboxEvent OrderPlacedEvent(string orderNumber) =>
        OutboxEvent.Create(OrderPlaced.AggregateType, orderNumber, OrderPlaced.EventType,
            new OrderPlaced(orderNumber, "SKU", 1, 1.00m, Now), Now);

    private async Task<OutboxEvent> AddAsync(params OutboxEvent[] events)
    {
        using var scope = _services.CreateScope();
        var dbContext = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        dbContext.OutboxEvents.AddRange(events);
        await dbContext.SaveChangesAsync();
        return events[0];
    }

    private async Task<OutboxEvent> FindAsync(Guid id)
    {
        using var scope = _services.CreateScope();
        var dbContext = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        return await dbContext.OutboxEvents.AsNoTracking().SingleAsync(e => e.Id == id);
    }

    private sealed class RecordingHandler(bool fail = false) : IOutboxEventHandler
    {
        public List<Guid> Handled { get; } = [];

        public string EventType => OrderPlaced.EventType;

        public Task HandleAsync(OutboxEvent outboxEvent, CancellationToken cancellationToken)
        {
            if (fail)
            {
                throw new InvalidOperationException("broker down");
            }
            Handled.Add(outboxEvent.Id);
            return Task.CompletedTask;
        }
    }

    private sealed class FixedTimeProvider(DateTime now) : TimeProvider
    {
        public override DateTimeOffset GetUtcNow() => new(now, TimeSpan.Zero);
    }
}

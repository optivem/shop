using Microsoft.EntityFrameworkCore;
using MyCompany.MyShop.Monolith.Data;

namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// Delivers outbox events to their handlers, at least once.
///
/// One <see cref="RelayBatchAsync"/> call is one transaction: lock a batch of due, unsent events (on PostgreSQL
/// <c>FOR UPDATE SKIP LOCKED</c>, so several instances can poll at once without taking the same row twice), hand each
/// to every handler of its type, then mark it sent. A failure in one handler fails the event, so all of its handlers
/// get it again on the next try: each handler must be idempotent. A handler that throws leaves its event unsent with
/// <c>attempts + 1</c> and a backed-off <c>next_attempt_at</c>; the rest of the batch carries on.
/// </summary>
public sealed class OutboxRelay
{
    public const int MaxErrorLength = 1000;

    private readonly IServiceScopeFactory _scopeFactory;
    private readonly Dictionary<string, List<IOutboxEventHandler>> _handlers;
    private readonly OutboxRelaySettings _settings;
    private readonly TimeProvider _timeProvider;
    private readonly ILogger<OutboxRelay> _logger;

    public OutboxRelay(IServiceScopeFactory scopeFactory, IEnumerable<IOutboxEventHandler> handlers, OutboxRelaySettings settings,
        TimeProvider timeProvider, ILogger<OutboxRelay> logger)
    {
        _scopeFactory = scopeFactory;
        _handlers = handlers.GroupBy(h => h.EventType).ToDictionary(g => g.Key, g => g.ToList());
        _settings = settings;
        _timeProvider = timeProvider;
        _logger = logger;
    }

    /// <summary>Relays one batch of due events. Returns how many were claimed (delivered or failed).</summary>
    public async Task<int> RelayBatchAsync(CancellationToken cancellationToken)
    {
        using var scope = _scopeFactory.CreateScope();
        var dbContext = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        await using var transaction = await dbContext.Database.BeginTransactionAsync(cancellationToken);

        var batch = await ClaimBatch(dbContext).ToListAsync(cancellationToken);
        foreach (var outboxEvent in batch)
        {
            await RelayAsync(outboxEvent, cancellationToken);
        }

        await dbContext.SaveChangesAsync(cancellationToken);
        await transaction.CommitAsync(cancellationToken);
        return batch.Count;
    }

    private IQueryable<OutboxEvent> ClaimBatch(AppDbContext dbContext)
    {
        var now = Now();
        if (dbContext.Database.IsNpgsql())
        {
            return dbContext.OutboxEvents.FromSql($"""
                SELECT * FROM outbox
                WHERE sent_at IS NULL AND attempts < {_settings.MaxAttempts} AND next_attempt_at <= {now}
                ORDER BY created_at, id LIMIT {_settings.BatchSize} FOR UPDATE SKIP LOCKED
                """);
        }

        return dbContext.OutboxEvents
            .Where(e => e.SentAt == null && e.Attempts < _settings.MaxAttempts && e.NextAttemptAt <= now)
            .OrderBy(e => e.CreatedAt).ThenBy(e => e.Id)
            .Take(_settings.BatchSize);
    }

    private async Task RelayAsync(OutboxEvent outboxEvent, CancellationToken cancellationToken)
    {
        try
        {
            if (!_handlers.TryGetValue(outboxEvent.EventType, out var handlers))
            {
                throw new InvalidOperationException($"No outbox handler for event type {outboxEvent.EventType}");
            }

            foreach (var handler in handlers)
            {
                await handler.HandleAsync(outboxEvent, cancellationToken);
            }

            outboxEvent.SentAt = Now();
        }
        catch (Exception e) when (e is not OperationCanceledException || !cancellationToken.IsCancellationRequested)
        {
            RecordFailure(outboxEvent, e);
        }
    }

    private void RecordFailure(OutboxEvent outboxEvent, Exception e)
    {
        var attempts = outboxEvent.Attempts + 1;
        outboxEvent.Attempts = attempts;
        outboxEvent.NextAttemptAt = Now() + _settings.Backoff(attempts);
        outboxEvent.LastError = Describe(e);
        if (attempts >= _settings.MaxAttempts)
        {
            _logger.LogError(e, "Outbox event {EventId} ({EventType}) failed {Attempts} times and will not be retried",
                outboxEvent.Id, outboxEvent.EventType, attempts);
        }
        else
        {
            _logger.LogWarning(e, "Outbox event {EventId} ({EventType}) failed (attempt {Attempts} of {MaxAttempts}); will retry",
                outboxEvent.Id, outboxEvent.EventType, attempts, _settings.MaxAttempts);
        }
    }

    private DateTime Now() => _timeProvider.GetUtcNow().UtcDateTime;

    private static string Describe(Exception e)
    {
        var text = e.GetType().FullName + ": " + e.Message;
        return text.Length <= MaxErrorLength ? text : text[..MaxErrorLength];
    }
}

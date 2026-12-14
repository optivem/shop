namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// Polls the outbox every <c>Outbox:Relay:PollInterval</c>; one batch at a time, so runs never overlap within one
/// instance. Registered only when there is a handler to deliver to and <c>Outbox:Relay:Enabled</c> is not false.
/// </summary>
public sealed class OutboxRelayService(OutboxRelay relay, OutboxRelaySettings settings, ILogger<OutboxRelayService> logger)
    : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(settings.PollInterval);
        while (await timer.WaitForNextTickAsync(stoppingToken))
        {
            try
            {
                await relay.RelayBatchAsync(stoppingToken);
            }
            catch (Exception ex) when (ex is not OperationCanceledException)
            {
                logger.LogWarning(ex, "Relaying the outbox failed; retrying next interval");
            }
        }
    }
}

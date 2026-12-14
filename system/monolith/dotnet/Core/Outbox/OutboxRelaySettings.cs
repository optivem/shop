namespace MyCompany.MyShop.Monolith.Core.Outbox;

/// <summary>
/// Bound from <c>Outbox:Relay</c>; every value has a default, so nothing needs to be configured.
/// <c>Enabled=false</c> (env <c>Outbox__Relay__Enabled=false</c>) switches the polling off: orders still write their
/// events, they just stay unsent until the relay is switched back on.
///
/// A failed delivery is retried after <c>InitialBackoff * BackoffMultiplier^(attempts - 1)</c>; after
/// <c>MaxAttempts</c> failures the event stays unsent and is no longer polled.
/// </summary>
public sealed class OutboxRelaySettings
{
    public const string Section = "Outbox:Relay";

    public bool Enabled { get; set; } = true;
    public TimeSpan PollInterval { get; set; } = TimeSpan.FromSeconds(2);
    public int BatchSize { get; set; } = 50;
    public int MaxAttempts { get; set; } = 5;
    public TimeSpan InitialBackoff { get; set; } = TimeSpan.FromSeconds(1);
    public double BackoffMultiplier { get; set; } = 2.0;

    /// <summary>The delay before the next try, once an event has failed <paramref name="attempts"/> times (1 or more).</summary>
    public TimeSpan Backoff(int attempts)
    {
        var factor = Math.Pow(BackoffMultiplier, Math.Max(0, attempts - 1));
        return TimeSpan.FromMilliseconds(Math.Round(InitialBackoff.TotalMilliseconds * factor));
    }
}

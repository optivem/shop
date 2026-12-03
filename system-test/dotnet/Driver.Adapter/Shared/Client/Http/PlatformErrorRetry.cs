using System.Globalization;
using System.Text.Json;

namespace Driver.Adapter.Shared.Client.Http;

// Retry rules for platform error pages (load balancer, front end) in front of the app.
internal static class PlatformErrorRetry
{
    public const int MaxRetries = 2;
    private const int MaxLoggedBody = 500;
    private static readonly TimeSpan Backoff = TimeSpan.FromSeconds(3);
    private static readonly TimeSpan MaxRetryDelay = TimeSpan.FromSeconds(30);
    private static readonly HashSet<int> Statuses = [502, 503, 504];

    public static bool IsRetryableStatus(int statusCode) => Statuses.Contains(statusCode);

    // A 502/503/504 whose body is not the app's JSON is a platform error page (load balancer, front end).
    public static bool IsPlatformError(int statusCode, string? contentType, string? body)
    {
        if (!IsRetryableStatus(statusCode))
        {
            return false;
        }
        if (contentType == null || !contentType.Contains("json", StringComparison.OrdinalIgnoreCase)
            || string.IsNullOrWhiteSpace(body))
        {
            return true;
        }
        try
        {
            using var _ = JsonDocument.Parse(body);
            return false;
        }
        catch (JsonException)
        {
            return true;
        }
    }

    // Retry-After (seconds or HTTP date) wins over the backoff; capped so a test never hangs.
    public static TimeSpan RetryDelay(string? retryAfter, int retryNumber)
    {
        var delay = Backoff * retryNumber;
        if (!string.IsNullOrWhiteSpace(retryAfter))
        {
            if (long.TryParse(retryAfter.Trim(), out var seconds))
            {
                delay = TimeSpan.FromSeconds(seconds);
            }
            else if (DateTimeOffset.TryParse(retryAfter.Trim(), CultureInfo.InvariantCulture,
                         DateTimeStyles.AssumeUniversal, out var date))
            {
                delay = date - DateTimeOffset.UtcNow;
            }
        }
        if (delay < TimeSpan.Zero)
        {
            return TimeSpan.Zero;
        }
        return delay > MaxRetryDelay ? MaxRetryDelay : delay;
    }

    public static string Truncate(string body)
        => body.Length > MaxLoggedBody ? body[..MaxLoggedBody] + "..." : body;
}

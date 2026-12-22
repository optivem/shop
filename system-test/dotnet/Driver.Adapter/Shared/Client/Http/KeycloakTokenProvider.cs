using System.Collections.Concurrent;
using System.Text.Json;

namespace Driver.Adapter.Shared.Client.Http;

/// <summary>
/// Acquires access tokens with the password grant (test realm only). Tokens are cached per
/// Keycloak instance and user for the lifetime of the process and refreshed shortly before expiry.
/// A transport failure or a 5xx is retried a few times, since Keycloak can drop connections under
/// parallel test load; a 4xx (e.g. bad credentials) is a definitive answer and fails at once.
/// </summary>
public sealed class KeycloakTokenProvider
{
    private const string ClientId = "shop-system-test";
    private static readonly TimeSpan ExpiryMargin = TimeSpan.FromSeconds(30);
    private const int MaxAttempts = 3;
    private static readonly TimeSpan RetryDelay = TimeSpan.FromMilliseconds(500);
    private static readonly ConcurrentDictionary<string, KeycloakTokenProvider> Providers = new();
    private static readonly HttpClient SharedHttpClient = new();

    private sealed record CachedToken(string Value, DateTimeOffset ExpiresAt);

    private readonly Uri _tokenUri;
    private readonly ConcurrentDictionary<TestUser, CachedToken> _cache = new();
    private readonly SemaphoreSlim _lock = new(1, 1);

    private KeycloakTokenProvider(string keycloakBaseUrl)
    {
        _tokenUri = new Uri(keycloakBaseUrl.TrimEnd('/') + "/realms/shop/protocol/openid-connect/token");
    }

    public static KeycloakTokenProvider ForBaseUrl(string keycloakBaseUrl)
        => Providers.GetOrAdd(keycloakBaseUrl, url => new KeycloakTokenProvider(url));

    public async Task<string> GetTokenAsync(TestUser user)
    {
        if (_cache.TryGetValue(user, out var cached) && IsValid(cached))
            return cached.Value;

        await _lock.WaitAsync();
        try
        {
            if (_cache.TryGetValue(user, out cached) && IsValid(cached))
                return cached.Value;

            var fresh = await FetchTokenAsync(user);
            _cache[user] = fresh;
            return fresh.Value;
        }
        finally
        {
            _lock.Release();
        }
    }

    private static bool IsValid(CachedToken token) => DateTimeOffset.UtcNow < token.ExpiresAt;

    private async Task<CachedToken> FetchTokenAsync(TestUser user)
    {
        var attempt = 0;
        while (true)
        {
            attempt++;
            try
            {
                return await FetchTokenOnceAsync(user);
            }
            catch (TransientTokenException e) when (attempt < MaxAttempts)
            {
                await Console.Error.WriteLineAsync($"[Keycloak] attempt {attempt}/{MaxAttempts} failed, retrying: {e.Message}");
                await Task.Delay(RetryDelay * attempt);
            }
        }
    }

    private async Task<CachedToken> FetchTokenOnceAsync(TestUser user)
    {
        var form = new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["grant_type"] = "password",
            ["client_id"] = ClientId,
            ["username"] = user.Username,
            ["password"] = user.Password
        });

        HttpResponseMessage response;
        try
        {
            response = await SharedHttpClient.PostAsync(_tokenUri, form);
        }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException)
        {
            throw new TransientTokenException($"Failed to acquire token for {user.Username} from {_tokenUri}: {e.Message}", e);
        }

        var body = await response.Content.ReadAsStringAsync();
        if ((int)response.StatusCode >= 500)
        {
            throw new TransientTokenException(
                $"Failed to acquire token for {user.Username} from {_tokenUri}: HTTP {(int)response.StatusCode} {body}", null);
        }
        if (!response.IsSuccessStatusCode)
        {
            throw new InvalidOperationException(
                $"Failed to acquire token for {user.Username} from {_tokenUri}: HTTP {(int)response.StatusCode} {body}"
                + LockoutHint((int)response.StatusCode, body));
        }

        using var json = JsonDocument.Parse(body);
        var root = json.RootElement;
        var expiresIn = root.TryGetProperty("expires_in", out var expiresInElement) ? expiresInElement.GetInt64() : 60;
        var expiresAt = DateTimeOffset.UtcNow.AddSeconds(expiresIn) - ExpiryMargin;
        return new CachedToken(root.GetProperty("access_token").GetString()!, expiresAt);
    }

    /// <summary>
    /// Keycloak's brute-force detection reports a locked-out user as a plain 401 <c>invalid_grant</c>
    /// ("Invalid user credentials"), so the bare response reads like a wrong password.
    /// </summary>
    private static string LockoutHint(int statusCode, string body) =>
        statusCode == 401 && body.Contains("invalid_grant", StringComparison.Ordinal)
            ? " (the user may be temporarily locked out by Keycloak brute-force detection;"
              + " check the realm's bruteForceProtected setting and its LOGIN_ERROR user_temporarily_disabled events)"
            : "";

    /// <summary>A failure worth retrying; after the last attempt it surfaces as is.</summary>
    private sealed class TransientTokenException(string message, Exception? inner)
        : InvalidOperationException(message, inner);
}

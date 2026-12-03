using System.Net;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;
using Common;

namespace Driver.Adapter.Shared.Client.Http;

public class JsonHttpClient<E> : IDisposable
{
    private const string ApplicationJson = "application/json";
    private const string RetryAfter = "Retry-After";

    private readonly JsonSerializerOptions _jsonOptions = new()
    {
        PropertyNameCaseInsensitive = true,
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        NumberHandling = JsonNumberHandling.AllowReadingFromString,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
        Converters = { new JsonStringEnumConverter(JsonNamingPolicy.CamelCase, allowIntegerValues: false) }
    };

    private readonly HttpClient _httpClient;
    private readonly string _baseUrl;
    private Func<Task<string?>>? _bearerTokenSource;
    private bool _disposed;

    public JsonHttpClient(string baseUrl)
        : this(new HttpClient { BaseAddress = new Uri(baseUrl) }, baseUrl)
    {
    }

    public JsonHttpClient(HttpClient httpClient, string baseUrl)
    {
        _httpClient = httpClient;
        _baseUrl = baseUrl;
    }

    /// <summary>
    /// Supplies the access token for each request (method, path), or null to send it without an
    /// Authorization header.
    /// </summary>
    public void SetBearerTokenSource(Func<Task<string?>> bearerTokenSource)
    {
        _bearerTokenSource = bearerTokenSource;
    }

    public void Dispose()
    {
        Dispose(true);
        GC.SuppressFinalize(this);
    }

    protected virtual void Dispose(bool disposing)
    {
        if (!_disposed)
        {
            if (disposing)
            {
                _httpClient?.Dispose();
            }
            _disposed = true;
        }
    }

    public async Task<Result<T, E>> GetAsync<T>(string path)
        => await GetResultOrFailureAsync<T>(await DoGetAsync(path));

    public async Task<Result<VoidValue, E>> GetAsync(string path)
        => await GetResultOrFailureAsync<VoidValue>(await DoGetAsync(path));

    /// <summary>
    /// GETs a non-JSON resource such as an image. The URL is resolved against the base URL the way a browser
    /// resolves a link, so a root-relative URL ("/erp/images/X.jpg") keeps only the base URL's scheme and host.
    /// </summary>
    public async Task<Result<BinaryResponse, E>> GetBinaryAsync(string url)
    {
        var uri = new Uri(new Uri(_baseUrl), url);
        var httpResponse = await SendRequest(() => new HttpRequestMessage(HttpMethod.Get, uri));

        if (!httpResponse.IsSuccessStatusCode)
        {
            return await GetResultOrFailureAsync<BinaryResponse>(httpResponse);
        }

        var body = await httpResponse.Content.ReadAsByteArrayAsync();
        return Result<BinaryResponse, E>.Success(new BinaryResponse(httpResponse.Content.Headers.ContentType?.MediaType, body));
    }

    public async Task<Result<T, E>> PostAsync<T>(string path, object request)
        => await GetResultOrFailureAsync<T>(await DoPostAsync(path, request));

    public async Task<Result<T, E>> PostAsync<T>(string path, object request, IReadOnlyDictionary<string, string> headers)
        => await GetResultOrFailureAsync<T>(await DoPostAsync(path, request, headers));

    public async Task<Result<VoidValue, E>> PostAsync(string path, object request)
        => await GetResultOrFailureAsync<VoidValue>(await DoPostAsync(path, request));

    public async Task<Result<VoidValue, E>> PostAsync(string path)
        => await GetResultOrFailureAsync<VoidValue>(await DoPostAsync(path));

    public async Task<Result<T, E>> PutAsync<T>(string path, object request)
        => await GetResultOrFailureAsync<T>(await DoPutAsync(path, request));

    public async Task<Result<VoidValue, E>> PutAsync(string path, object request)
        => await GetResultOrFailureAsync<VoidValue>(await DoPutAsync(path, request));

    public async Task<Result<T, E>> DeleteAsync<T>(string path)
        => await GetResultOrFailureAsync<T>(await DoDeleteAsync(path));

    public async Task<Result<VoidValue, E>> DeleteAsync(string path)
        => await GetResultOrFailureAsync<VoidValue>(await DoDeleteAsync(path));

    private async Task<HttpResponseMessage> DoGetAsync(string path)
    {
        var uri = GetUri(path);
        return await SendRequest(() => new HttpRequestMessage(HttpMethod.Get, uri));
    }

    #region Helpers

    private Uri GetUri(string path)
    {
        return new Uri(_baseUrl + path);
    }

    private Task<HttpResponseMessage> DoPostAsync(string path, object request)
        => DoPostAsync(path, request, new Dictionary<string, string>());

    private async Task<HttpResponseMessage> DoPostAsync(string path, object request, IReadOnlyDictionary<string, string> headers)
    {
        var uri = GetUri(path);
        var jsonBody = SerializeRequest(request);
        return await SendRequest(() =>
        {
            var httpRequest = new HttpRequestMessage(HttpMethod.Post, uri)
            {
                Content = new StringContent(jsonBody, Encoding.UTF8, ApplicationJson)
            };
            foreach (var (name, value) in headers)
            {
                httpRequest.Headers.Add(name, value);
            }
            return httpRequest;
        });
    }

    private async Task<HttpResponseMessage> DoPostAsync(string path)
    {
        var uri = GetUri(path);
        return await SendRequest(() => new HttpRequestMessage(HttpMethod.Post, uri)
        {
            Content = new StringContent(string.Empty, Encoding.UTF8, ApplicationJson)
        });
    }

    private async Task<HttpResponseMessage> DoPutAsync(string path, object request)
    {
        var uri = GetUri(path);
        var jsonBody = SerializeRequest(request);
        return await SendRequest(() => new HttpRequestMessage(HttpMethod.Put, uri)
        {
            Content = new StringContent(jsonBody, Encoding.UTF8, ApplicationJson)
        });
    }

    private async Task<HttpResponseMessage> DoDeleteAsync(string path)
    {
        var uri = GetUri(path);
        return await SendRequest(() => new HttpRequestMessage(HttpMethod.Delete, uri));
    }

    private async Task<HttpResponseMessage> SendRequest(Func<HttpRequestMessage> createRequest)
    {
        var retry = 0;
        while (true)
        {
            var httpRequest = createRequest();
            var httpResponse = await SendOnce(httpRequest);
            var body = await ReadPlatformErrorBodyAsync(httpResponse);
            if (body == null)
            {
                return httpResponse;
            }
            var status = (int)httpResponse.StatusCode;
            var label = $"{httpRequest.Method} {httpRequest.RequestUri}";
            if (retry >= PlatformErrorRetry.MaxRetries)
            {
                throw new InvalidOperationException(
                    $"Platform error: HTTP {status} from {label} persisted after {PlatformErrorRetry.MaxRetries} retries (not the app's JSON response). Response body: {PlatformErrorRetry.Truncate(body)}");
            }
            var retryAfter = httpResponse.Headers.TryGetValues(RetryAfter, out var values) ? values.FirstOrDefault() : null;
            var delay = PlatformErrorRetry.RetryDelay(retryAfter, retry + 1);
            await Console.Error.WriteLineAsync(
                $"[JsonHttpClient] platform error HTTP {status} from {label}, retry {retry + 1}/{PlatformErrorRetry.MaxRetries} in {(long)delay.TotalMilliseconds} ms");
            httpResponse.Dispose();
            await Task.Delay(delay);
            retry++;
        }
    }

    // The body of a platform error page, or null when the response is not one.
    private static async Task<string?> ReadPlatformErrorBodyAsync(HttpResponseMessage httpResponse)
    {
        var status = (int)httpResponse.StatusCode;
        if (!PlatformErrorRetry.IsRetryableStatus(status))
        {
            return null;
        }
        var body = await httpResponse.Content.ReadAsStringAsync();
        return PlatformErrorRetry.IsPlatformError(status, httpResponse.Content.Headers.ContentType?.ToString(), body) ? body : null;
    }

    private async Task<HttpResponseMessage> SendOnce(HttpRequestMessage httpRequest)
    {
        var tokenSource = _bearerTokenSource;
        if (tokenSource != null)
        {
            var token = await tokenSource();
            if (token != null)
            {
                httpRequest.Headers.Authorization = new AuthenticationHeaderValue("Bearer", token);
            }
        }

        return await _httpClient.SendAsync(httpRequest);
    }

    private string SerializeRequest(object request)
    {
        return JsonSerializer.Serialize(request, _jsonOptions);
    }

    // A rejection without a body (for example a bare 401) still has to surface its status.
    private static E CreateEmptyBodyError(int statusCode)
    {
        var instance = Activator.CreateInstance<E>();
        var statusProperty = typeof(E).GetProperty("Status");
        if (statusProperty != null && (statusProperty.PropertyType == typeof(int) || statusProperty.PropertyType == typeof(int?)))
        {
            statusProperty.SetValue(instance, statusCode);
        }
        return instance;
    }

    // A non-JSON error body (e.g. an HTML error page) must still name the status, request and body.
    private E DeserializeErrorBody(string errorBody, HttpResponseMessage httpResponse)
    {
        try
        {
            return JsonSerializer.Deserialize<E>(errorBody, _jsonOptions)!;
        }
        catch (JsonException ex)
        {
            var request = httpResponse.RequestMessage;
            throw new InvalidOperationException(
                $"HTTP {(int)httpResponse.StatusCode} from {request?.Method} {request?.RequestUri} has a non-JSON error body: {PlatformErrorRetry.Truncate(errorBody)}",
                ex);
        }
    }

    private static void CaptureResponseMetadata(E error, HttpResponseMessage httpResponse)
    {
        if (error is IResponseMetadataAware aware)
        {
            var retryAfter = httpResponse.Headers.TryGetValues(RetryAfter, out var values) ? values.FirstOrDefault() : null;
            aware.CaptureResponseMetadata((int)httpResponse.StatusCode, retryAfter, httpResponse.Content.Headers.ContentType?.MediaType);
        }
    }

    private static async Task<T> ReadResponseAsync<T>(HttpResponseMessage httpResponse, JsonSerializerOptions jsonOptions)
    {
        var responseBody = await httpResponse.Content.ReadAsStringAsync();
        return JsonSerializer.Deserialize<T>(responseBody, jsonOptions)!;
    }

    private async Task<Result<T, E>> GetResultOrFailureAsync<T>(HttpResponseMessage httpResponse)
    {
        if (!httpResponse.IsSuccessStatusCode)
        {
            var errorBody = await httpResponse.Content.ReadAsStringAsync();
            var error = string.IsNullOrWhiteSpace(errorBody)
                ? CreateEmptyBodyError((int)httpResponse.StatusCode)
                : DeserializeErrorBody(errorBody, httpResponse);
            CaptureResponseMetadata(error, httpResponse);
            return Result<T, E>.Failure(error);
        }

        if (typeof(T) == typeof(VoidValue) || httpResponse.StatusCode == HttpStatusCode.NoContent)
        {
            return Result<T, E>.Success(default!);
        }

        var response = await ReadResponseAsync<T>(httpResponse, _jsonOptions);
        return Result<T, E>.Success(response);
    }

    #endregion
}

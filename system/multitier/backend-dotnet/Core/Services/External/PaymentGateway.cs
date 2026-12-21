using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Polly;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Exceptions;

namespace MyCompany.MyShop.Backend.Core.Services.External;

/// <summary>
/// Takes payments through the payment provider. A payment is a POST, so its resilience pipeline never retries it
/// (a timeout does not say whether the first attempt went through); it still goes through its own circuit breaker.
/// </summary>
public class PaymentGateway
{
    private readonly HttpClient _httpClient;
    private readonly string _paymentUrl;
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    public PaymentGateway(HttpClient httpClient, IConfiguration configuration)
    {
        _httpClient = httpClient;
        _paymentUrl = Environment.GetEnvironmentVariable("PAYMENT_API_URL") ?? configuration["Payment:Url"] ?? "http://localhost:9001/payment";
    }

    /// <summary>
    /// Asks the payment provider to take <paramref name="amount"/>. Approved and declined are both answers and are
    /// returned; no answer (unreachable, an error status, a body that cannot be read) is a
    /// <see cref="PaymentUnavailableException"/>. The token is passed on unchanged and never logged.
    /// </summary>
    public virtual async Task<PaymentPayResponse> PayAsync(decimal amount, string paymentToken)
    {
        var url = $"{_paymentUrl}/api/payments";

        try
        {
            var response = await _httpClient.PostAsJsonAsync(url,
                new PaymentPayRequest { Amount = amount, PaymentToken = paymentToken }, JsonOptions);

            if (response.StatusCode != HttpStatusCode.OK)
            {
                var body = await response.Content.ReadAsStringAsync();
                throw new PaymentUnavailableException($"Payment API returned status {(int)response.StatusCode}. URL: {url}. Response: {body}");
            }

            var content = await response.Content.ReadAsStringAsync();
            return JsonSerializer.Deserialize<PaymentPayResponse>(content, JsonOptions)
                ?? throw new PaymentUnavailableException($"Payment API returned an empty body. URL: {url}");
        }
        catch (System.Exception e) when (e is HttpRequestException or TaskCanceledException or ExecutionRejectedException or JsonException)
        {
            throw new PaymentUnavailableException($"Failed to take a payment at URL: {url}. Error: {e.GetType().Name}: {e.Message}", e);
        }
    }
}

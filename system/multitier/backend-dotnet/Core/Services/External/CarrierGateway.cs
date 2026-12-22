using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.Extensions.Logging.Abstractions;
using Polly;
using Polly.Timeout;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Exceptions;

namespace MyCompany.MyShop.Backend.Core.Services.External;

/// <summary>
/// Ships orders through the carrier, cancels and reads back their shipments. A shipment is created with the order
/// number as its idempotency key, so asking twice for one order books one shipment. The resilience pipeline never
/// retries a POST; only a create that timed out is repeated, once. Reading a shipment is a GET and is retried.
/// </summary>
public class CarrierGateway
{
    private readonly HttpClient _httpClient;
    private readonly string _carrierUrl;
    // A status sent as a number is not one the carrier defines, so it is refused rather than read by position.
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web)
    {
        Converters = { new JsonStringEnumConverter(allowIntegerValues: false) }
    };

    private const string IdempotencyKeyHeader = "Idempotency-Key";

    private readonly ILogger<CarrierGateway> _logger;

    // The column that stores it holds no more.
    private const int MaxTrackingNumberLength = 255;

    public CarrierGateway(HttpClient httpClient, IConfiguration configuration, ILogger<CarrierGateway>? logger = null)
    {
        _logger = logger ?? NullLogger<CarrierGateway>.Instance;
        _httpClient = httpClient;
        _carrierUrl = Environment.GetEnvironmentVariable("CARRIER_API_URL") ?? configuration["Carrier:Url"] ?? "http://localhost:9001/carrier";
    }

    /// <summary>
    /// Asks the carrier to ship the order and returns its shipment, which always has a tracking number. A request
    /// that times out is repeated once with the same idempotency key, which returns a shipment the carrier had
    /// already booked. No usable answer (unreachable, any status but 201, a body that cannot be read or names no tracking number) is a
    /// <see cref="CarrierUnavailableException"/>.
    /// </summary>
    public virtual async Task<CarrierShipmentResponse> CreateShipmentAsync(string orderNumber)
    {
        var url = $"{_carrierUrl}/api/shipments";

        try
        {
            try
            {
                return await PostShipmentAsync(url, orderNumber);
            }
            catch (System.Exception e) when (IsTimeout(e))
            {
                _logger.LogWarning(e,
                    "Creating the shipment of order {OrderNumber} timed out; asking once more with the same idempotency key",
                    orderNumber);
                return await PostShipmentAsync(url, orderNumber);
            }
        }
        catch (System.Exception e) when (IsNoAnswer(e))
        {
            throw new CarrierUnavailableException(CarrierOperation.Shipping,
                $"Failed to create a shipment at URL: {url}. Error: {e.GetType().Name}: {e.Message}", e);
        }
    }

    private async Task<CarrierShipmentResponse> PostShipmentAsync(string url, string orderNumber)
    {
        using var request = new HttpRequestMessage(HttpMethod.Post, url)
        {
            Content = JsonContent.Create(new CarrierShipmentRequest { OrderNumber = orderNumber }, options: JsonOptions)
        };
        request.Headers.Add(IdempotencyKeyHeader, orderNumber);

        var response = await _httpClient.SendAsync(request);
        var body = await response.Content.ReadAsStringAsync();

        if (response.StatusCode != HttpStatusCode.Created)
        {
            throw UnexpectedStatus(CarrierOperation.Shipping, url, response.StatusCode, body);
        }

        var shipment = JsonSerializer.Deserialize<CarrierShipmentResponse>(body, JsonOptions);
        if (string.IsNullOrWhiteSpace(shipment?.TrackingNumber) || shipment.TrackingNumber.Length > MaxTrackingNumberLength)
        {
            throw new CarrierUnavailableException(CarrierOperation.Shipping,
                $"Carrier API returned no usable tracking number. URL: {url}. Response: {body}");
        }

        return shipment;
    }

    /// <summary>
    /// Cancels the shipment at the carrier. Any answer but 200 is a <see cref="CarrierUnavailableException"/>.
    /// </summary>
    public virtual async Task CancelShipmentAsync(string trackingNumber)
    {
        var url = $"{_carrierUrl}/api/shipments/{Uri.EscapeDataString(trackingNumber)}/cancel";

        try
        {
            var response = await _httpClient.PostAsync(url, content: null);

            if (response.StatusCode != HttpStatusCode.OK)
            {
                var body = await response.Content.ReadAsStringAsync();
                throw UnexpectedStatus(CarrierOperation.Shipping, url, response.StatusCode, body);
            }
        }
        catch (System.Exception e) when (IsNoAnswer(e))
        {
            throw new CarrierUnavailableException(CarrierOperation.Shipping,
                $"Failed to cancel a shipment at URL: {url}. Error: {e.GetType().Name}: {e.Message}", e);
        }
    }

    /// <summary>
    /// The shipment as the carrier reports it now, always with a status. No usable answer (unreachable, an error
    /// status, a tracking number it does not know, a body that cannot be read) is a
    /// <see cref="CarrierUnavailableException"/>.
    /// </summary>
    public virtual async Task<CarrierShipmentResponse> GetShipmentAsync(string trackingNumber)
    {
        var url = $"{_carrierUrl}/api/shipments/{Uri.EscapeDataString(trackingNumber)}";

        try
        {
            var response = await _httpClient.GetAsync(url);
            var body = await response.Content.ReadAsStringAsync();

            if (response.StatusCode != HttpStatusCode.OK)
            {
                throw UnexpectedStatus(CarrierOperation.Tracking, url, response.StatusCode, body);
            }

            var shipment = JsonSerializer.Deserialize<CarrierShipmentResponse>(body, JsonOptions);
            if (shipment?.Status is null)
            {
                throw new CarrierUnavailableException(CarrierOperation.Tracking,
                    $"Carrier API returned no known shipment status. URL: {url}. Response: {body}");
            }

            return shipment;
        }
        catch (System.Exception e) when (IsNoAnswer(e))
        {
            throw new CarrierUnavailableException(CarrierOperation.Tracking,
                $"Failed to fetch a shipment from URL: {url}. Error: {e.GetType().Name}: {e.Message}", e);
        }
    }

    private static bool IsTimeout(System.Exception e) => e is TimeoutRejectedException or TaskCanceledException;

    private static bool IsNoAnswer(System.Exception e) =>
        e is HttpRequestException or TaskCanceledException or ExecutionRejectedException or JsonException
            or InvalidOperationException; // a body in a charset that does not exist

    private static CarrierUnavailableException UnexpectedStatus(CarrierOperation operation, string url, HttpStatusCode status, string body) =>
        new(operation, $"Carrier API returned status {(int)status}. URL: {url}. Response: {body}");
}

using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using System.Text.Json.Serialization;
using Polly;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Exceptions;

namespace MyCompany.MyShop.Backend.Core.Services.External;

/// <summary>
/// Ships orders through the carrier and reads back their shipments. Creating a shipment is a POST, so its
/// resilience pipeline never retries it (a retry could ship the order twice); reading a shipment is a GET and is.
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

    // The column that stores it holds no more.
    private const int MaxTrackingNumberLength = 255;

    public CarrierGateway(HttpClient httpClient, IConfiguration configuration)
    {
        _httpClient = httpClient;
        _carrierUrl = Environment.GetEnvironmentVariable("CARRIER_API_URL") ?? configuration["Carrier:Url"] ?? "http://localhost:9001/carrier";
    }

    /// <summary>
    /// Asks the carrier to ship the order and returns the new shipment, which always has a tracking number. No
    /// usable answer (unreachable, any status but 201, a body that cannot be read or names no tracking number) is a
    /// <see cref="CarrierUnavailableException"/>.
    /// </summary>
    public virtual async Task<CarrierShipmentResponse> CreateShipmentAsync(string orderNumber)
    {
        var url = $"{_carrierUrl}/api/shipments";

        try
        {
            var response = await _httpClient.PostAsJsonAsync(url, new CarrierShipmentRequest { OrderNumber = orderNumber }, JsonOptions);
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
        catch (System.Exception e) when (IsNoAnswer(e))
        {
            throw new CarrierUnavailableException(CarrierOperation.Shipping,
                $"Failed to create a shipment at URL: {url}. Error: {e.GetType().Name}: {e.Message}", e);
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

    private static bool IsNoAnswer(System.Exception e) =>
        e is HttpRequestException or TaskCanceledException or ExecutionRejectedException or JsonException
            or InvalidOperationException; // a body in a charset that does not exist

    private static CarrierUnavailableException UnexpectedStatus(CarrierOperation operation, string url, HttpStatusCode status, string body) =>
        new(operation, $"Carrier API returned status {(int)status}. URL: {url}. Response: {body}");
}

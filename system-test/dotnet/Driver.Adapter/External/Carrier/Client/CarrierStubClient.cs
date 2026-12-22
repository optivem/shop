using Common;
using Driver.Adapter.External.Carrier.Client.Dtos;
using Driver.Adapter.External.Carrier.Client.Dtos.Error;
using Driver.Adapter.Shared.Client.Http;
using Driver.Adapter.Shared.Client.WireMock;

namespace Driver.Adapter.External.Carrier.Client;

public class CarrierStubClient : BaseCarrierClient
{
    private const string WireMockShipmentsEndpoint = "/carrier/api/shipments";

    private readonly JsonWireMockClient _wireMockClient;

    public CarrierStubClient(string baseUrl) : base(baseUrl)
    {
        _wireMockClient = new JsonWireMockClient(baseUrl);
    }

    public Task<Result<VoidValue, ExtCarrierErrorResponse>> ConfigureCreateShipmentAsync(ExtShipmentResponse response)
        => _wireMockClient.StubPostAsync(WireMockShipmentsEndpoint, HttpStatus.Created, response)
            .MapErrorAsync(ExtCarrierErrorResponse.From);

    /// <summary>Answers only the create request for this order, so shipments created in parallel keep their own answers.</summary>
    public Task<Result<VoidValue, ExtCarrierErrorResponse>> ConfigureCreateShipmentForAsync(string orderNumber, ExtShipmentResponse response)
        => _wireMockClient.StubPostWithJsonFieldAsync(WireMockShipmentsEndpoint, "$.orderNumber", orderNumber, HttpStatus.Created, response)
            .MapErrorAsync(ExtCarrierErrorResponse.From);

    public Task<Result<VoidValue, ExtCarrierErrorResponse>> ConfigureCreateShipmentUnavailableAsync()
        => _wireMockClient.StubPostAsync(WireMockShipmentsEndpoint, HttpStatus.ServiceUnavailable,
                ExtCarrierErrorResponse.From("Carrier is temporarily unavailable"))
            .MapErrorAsync(ExtCarrierErrorResponse.From);

    public Task<Result<VoidValue, ExtCarrierErrorResponse>> ConfigureGetShipmentAsync(ExtShipmentResponse response)
        => _wireMockClient.StubGetAsync($"{WireMockShipmentsEndpoint}/{response.TrackingNumber}", HttpStatus.Ok, response)
            .MapErrorAsync(ExtCarrierErrorResponse.From);

    public Task RemoveStubsAsync() => _wireMockClient.RemoveStubsAsync();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
            _wireMockClient?.Dispose();
        base.Dispose(disposing);
    }
}

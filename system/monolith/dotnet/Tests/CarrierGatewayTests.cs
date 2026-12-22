using System.Net;
using System.Text;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using MyCompany.MyShop.Monolith.Api.Resilience;
using MyCompany.MyShop.Monolith.Core.Dtos.External;
using MyCompany.MyShop.Monolith.Core.Exceptions;
using MyCompany.MyShop.Monolith.Core.Services.External;
using Xunit;

namespace MyCompany.MyShop.Monolith.Tests;

/// <summary>
/// The carrier gateway behind the production resilience pipeline, with the carrier scripted at the HTTP boundary:
/// shipping an order returns its tracking number and is never retried, a shipment is read back with its status, and
/// every answer that cannot be used is "unavailable".
/// </summary>
public class CarrierGatewayTests
{
    private const string InTransit = """{"trackingNumber":"TRK-000001","orderNumber":"ORD-1","status":"IN_TRANSIT"}""";
    private const string Delivered = """{"trackingNumber":"TRK-000001","orderNumber":"ORD-1","status":"DELIVERED"}""";

    private static CarrierGateway Gateway(ScriptedCarrierHandler carrier)
    {
        var configuration = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        {
            ["Carrier:Url"] = "http://carrier.test/carrier",
            ["Resilience:Carrier:MaxAttempts"] = "3",
            ["Resilience:Carrier:RetryBaseDelayMilliseconds"] = "1",
            ["Resilience:Carrier:MinimumThroughput"] = "100"
        }).Build();
        var services = new ServiceCollection();
        services.AddLogging();
        services.AddSingleton<IConfiguration>(configuration);
        services.AddHttpClient<CarrierGateway>()
            .AddShopResilience("Carrier", configuration)
            .ConfigurePrimaryHttpMessageHandler(() => carrier);
        return services.BuildServiceProvider().GetRequiredService<CarrierGateway>();
    }

    [Fact]
    public async Task CreateShipmentAsync_PostsTheOrderNumberAndReturnsTheTrackingNumber()
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.Created, InTransit);

        var shipment = await Gateway(carrier).CreateShipmentAsync("ORD-1");

        Assert.Equal("TRK-000001", shipment.TrackingNumber);
        Assert.Equal(HttpMethod.Post, carrier.Method);
        Assert.Equal("http://carrier.test/carrier/api/shipments", carrier.Uri);
        Assert.Equal("""{"orderNumber":"ORD-1"}""", carrier.Body);
    }

    [Theory]
    [InlineData(HttpStatusCode.OK, InTransit)]
    [InlineData(HttpStatusCode.ServiceUnavailable, "{}")]
    [InlineData(HttpStatusCode.BadRequest, """{"message":"orderNumber is required"}""")]
    [InlineData(HttpStatusCode.Created, """{"orderNumber":"ORD-1","status":"IN_TRANSIT"}""")]
    [InlineData(HttpStatusCode.Created, """{"trackingNumber":" ","orderNumber":"ORD-1","status":"IN_TRANSIT"}""")]
    [InlineData(HttpStatusCode.Created, "null")]
    [InlineData(HttpStatusCode.Created, "not json")]
    public async Task CreateShipmentAsync_NoUsableAnswerIsCarrierUnavailable(HttpStatusCode status, string body)
    {
        var gateway = Gateway(new ScriptedCarrierHandler(status, body));

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(() => gateway.CreateShipmentAsync("ORD-1"));

        Assert.Equal(CarrierOperation.Shipping, ex.Operation);
    }

    [Fact]
    public async Task CreateShipmentAsync_ATrackingNumberTooLongToStoreIsCarrierUnavailable()
    {
        var body = $$"""{"trackingNumber":"{{new string('9', 256)}}","orderNumber":"ORD-1","status":"IN_TRANSIT"}""";

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(
            () => Gateway(new ScriptedCarrierHandler(HttpStatusCode.Created, body)).CreateShipmentAsync("ORD-1"));

        Assert.Equal(CarrierOperation.Shipping, ex.Operation);
    }

    [Fact]
    public async Task CreateShipmentAsync_AnUnreachableCarrierIsUnavailableAndNotAskedTwice()
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.Created, InTransit) { ConnectionFailures = 1 };

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(() => Gateway(carrier).CreateShipmentAsync("ORD-1"));

        Assert.Equal(CarrierOperation.Shipping, ex.Operation);
        Assert.Equal(1, carrier.Calls);
    }

    [Fact]
    public async Task CreateShipmentAsync_SendsTheOrderNumberAsTheIdempotencyKey()
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.Created, InTransit);

        await Gateway(carrier).CreateShipmentAsync("ORD-1");

        Assert.Equal("ORD-1", carrier.IdempotencyKey);
    }

    [Fact]
    public async Task CancelShipmentAsync_PostsToTheShipmentsCancelRoute()
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.OK, "{}");

        await Gateway(carrier).CancelShipmentAsync("TRK-000001");

        Assert.Equal(HttpMethod.Post, carrier.Method);
        Assert.Equal("http://carrier.test/carrier/api/shipments/TRK-000001/cancel", carrier.Uri);
    }

    [Theory]
    [InlineData(HttpStatusCode.NotFound)]
    [InlineData(HttpStatusCode.Conflict)]
    [InlineData(HttpStatusCode.ServiceUnavailable)]
    public async Task CancelShipmentAsync_ARefusedCancelIsCarrierUnavailableAndNotAskedTwice(HttpStatusCode status)
    {
        var carrier = new ScriptedCarrierHandler(status, "{}");

        await Assert.ThrowsAsync<CarrierUnavailableException>(() => Gateway(carrier).CancelShipmentAsync("TRK-000001"));

        Assert.Equal(1, carrier.Calls);
    }

    [Theory]
    [InlineData(InTransit, CarrierShipmentStatus.IN_TRANSIT)]
    [InlineData(Delivered, CarrierShipmentStatus.DELIVERED)]
    public async Task GetShipmentAsync_ReturnsTheCarriersStatus(string body, CarrierShipmentStatus expected)
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.OK, body);

        var shipment = await Gateway(carrier).GetShipmentAsync("TRK-000001");

        Assert.Equal(expected, shipment.Status);
        Assert.Equal(HttpMethod.Get, carrier.Method);
        Assert.Equal("http://carrier.test/carrier/api/shipments/TRK-000001", carrier.Uri);
    }

    [Fact]
    public async Task GetShipmentAsync_IsRetriedWhenTheCarrierIsBrieflyUnreachable()
    {
        var carrier = new ScriptedCarrierHandler(HttpStatusCode.OK, Delivered) { ConnectionFailures = 2 };

        var shipment = await Gateway(carrier).GetShipmentAsync("TRK-000001");

        Assert.Equal(CarrierShipmentStatus.DELIVERED, shipment.Status);
        Assert.Equal(3, carrier.Calls);
    }

    [Theory]
    [InlineData(HttpStatusCode.NotFound, """{"message":"Shipment not found"}""")]
    [InlineData(HttpStatusCode.InternalServerError, "{}")]
    [InlineData(HttpStatusCode.OK, """{"trackingNumber":"TRK-000001"}""")]
    [InlineData(HttpStatusCode.OK, """{"trackingNumber":"TRK-000001","status":"LOST"}""")]
    [InlineData(HttpStatusCode.OK, """{"trackingNumber":"TRK-000001","status":7}""")]
    [InlineData(HttpStatusCode.OK, """{"trackingNumber":"TRK-000001","status":1}""")]
    [InlineData(HttpStatusCode.OK, """{"trackingNumber":"TRK-000001","status":"1"}""")]
    [InlineData(HttpStatusCode.OK, "null")]
    [InlineData(HttpStatusCode.OK, "not json")]
    public async Task GetShipmentAsync_NoUsableAnswerIsCarrierUnavailable(HttpStatusCode status, string body)
    {
        var gateway = Gateway(new ScriptedCarrierHandler(status, body));

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(() => gateway.GetShipmentAsync("TRK-000001"));

        Assert.Equal(CarrierOperation.Tracking, ex.Operation);
    }

    private sealed class ScriptedCarrierHandler(HttpStatusCode status, string body) : HttpMessageHandler
    {
        /// <summary>The first N calls fail to connect.</summary>
        public int ConnectionFailures { get; init; }

        public int Calls { get; private set; }
        public HttpMethod? Method { get; private set; }
        public string? Uri { get; private set; }
        public string Body { get; private set; } = string.Empty;
        public string? IdempotencyKey { get; private set; }

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            Calls++;
            if (Calls <= ConnectionFailures)
            {
                throw new HttpRequestException("Connection refused");
            }

            Method = request.Method;
            Uri = request.RequestUri!.ToString();
            IdempotencyKey = request.Headers.TryGetValues("Idempotency-Key", out var keys) ? keys.Single() : null;
            Body = request.Content == null ? string.Empty : await request.Content.ReadAsStringAsync(cancellationToken);
            return new HttpResponseMessage(status) { Content = new StringContent(body, Encoding.UTF8, "application/json") };
        }
    }
}

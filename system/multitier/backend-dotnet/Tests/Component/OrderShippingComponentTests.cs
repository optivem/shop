using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;
using MyCompany.MyShop.Backend.Tests.Support;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Component;

/// <summary>Shipping and tracking over HTTP: an admin ships the order, its owner tracks it, and each refusal is a problem detail.</summary>
public class OrderShippingComponentTests : IClassFixture<WebApplicationFactory<Program>>
{
    private const string Owner = "shipping-owner";

    private readonly WebApplicationFactory<Program> _factory;
    private readonly StubCarrierHandler _carrier = new();
    private readonly string _orderNumber = $"ORD-{Guid.NewGuid()}";

    public OrderShippingComponentTests(WebApplicationFactory<Program> factory)
    {
        _factory = factory.WithWebHostBuilder(builder =>
        {
            builder.UseTestAuth();
            builder.ConfigureServices(services =>
            {
                var descriptor = services.SingleOrDefault(
                    d => d.ServiceType == typeof(DbContextOptions<AppDbContext>));
                if (descriptor != null)
                    services.Remove(descriptor);
                services.RemoveAll<IDbContextOptionsConfiguration<AppDbContext>>();

                services.AddDbContext<AppDbContext>(options =>
                    options.UseInMemoryDatabase("OrderShippingTestDb"));
                services.AddScoped(sp => new CarrierGateway(new HttpClient(_carrier, disposeHandler: false), sp.GetRequiredService<IConfiguration>()));
            });
        });
    }

    [Fact]
    public async Task AnAdminShipsAnOrderAndItsOwnerTracksIt()
    {
        await SeedPlacedOrder();

        _carrier.Ships("TRK-000001");
        var ship = await Call(HttpMethod.Post, "ship", AdminToken);
        _carrier.Reports("IN_TRANSIT");
        var tracking = await Call(HttpMethod.Get, "tracking", OwnerToken);

        Assert.Equal(HttpStatusCode.NoContent, ship.StatusCode);
        Assert.Equal(HttpStatusCode.OK, tracking.StatusCode);
        Assert.Equal("""{"trackingNumber":"TRK-000001","status":"IN_TRANSIT"}""", await tracking.Content.ReadAsStringAsync());
    }

    [Fact]
    public async Task ShippingWithTheCarrierDownIsServiceUnavailableAndTheOrderStaysPlaced()
    {
        await SeedPlacedOrder();
        _carrier.Answers(HttpStatusCode.InternalServerError);

        await AssertProblem(await Call(HttpMethod.Post, "ship", AdminToken),
            HttpStatusCode.ServiceUnavailable, "Shipping is temporarily unavailable");
        await AssertProblem(await Call(HttpMethod.Get, "tracking", OwnerToken),
            HttpStatusCode.UnprocessableEntity, "Order has no shipment to track");
    }

    [Fact]
    public async Task AShippedOrderCannotBeShippedAgainAndItsTrackingNeedsTheCarrier()
    {
        await SeedPlacedOrder();
        _carrier.Ships("TRK-000001");
        await Call(HttpMethod.Post, "ship", AdminToken);

        await AssertProblem(await Call(HttpMethod.Post, "ship", AdminToken),
            HttpStatusCode.UnprocessableEntity, "Order cannot be shipped in its current status");
        _carrier.Answers(HttpStatusCode.NotFound);
        await AssertProblem(await Call(HttpMethod.Get, "tracking", OwnerToken),
            HttpStatusCode.ServiceUnavailable, "Tracking is temporarily unavailable");
    }

    [Fact]
    public async Task AnotherCustomerCannotTrackTheOrder()
    {
        await SeedPlacedOrder();

        var response = await Call(HttpMethod.Get, "tracking", OtherCustomerToken);

        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
    }

    private static string AdminToken => TestAuth.AdminToken;
    private static string OwnerToken => TestAuth.CustomerTokenFor(Owner);
    private static string OtherCustomerToken => TestAuth.CustomerTokenFor("someone-else");

    private static async Task AssertProblem(HttpResponseMessage response, HttpStatusCode status, string detail)
    {
        Assert.Equal(status, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
        using var body = JsonDocument.Parse(await response.Content.ReadAsStringAsync());
        Assert.Equal(detail, body.RootElement.GetProperty("detail").GetString());
    }

    private async Task<HttpResponseMessage> Call(HttpMethod method, string action, string token)
    {
        var request = new HttpRequestMessage(method, $"/api/orders/{_orderNumber}/{action}");
        request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", token);
        return await _factory.CreateClient().SendAsync(request);
    }

    private async Task SeedPlacedOrder()
    {
        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<AppDbContext>();
        db.Orders.Add(new Order
        {
            OrderNumber = _orderNumber,
            OrderTimestamp = DateTime.UtcNow,
            Country = "US",
            Sku = "BOOK-123",
            Quantity = 1,
            UnitPrice = 10m,
            BasePrice = 10m,
            SubtotalPrice = 10m,
            TaxRate = 0.10m,
            TaxAmount = 1m,
            TotalPrice = 11m,
            Status = OrderStatus.PLACED,
            Owner = Owner,
            OwnerName = Owner
        });
        await db.SaveChangesAsync();
    }
}

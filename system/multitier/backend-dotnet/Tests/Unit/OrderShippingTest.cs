using System.Net;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Backend.Core.Dtos;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Exceptions;
using MyCompany.MyShop.Backend.Core.Services;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;
using MyCompany.MyShop.Backend.Tests.Support;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

/// <summary>
/// Shipping an order through the carrier (UC-012) and tracking it (UC-015): the real order service over an
/// in-memory database.
/// </summary>
public class OrderShippingTest : IDisposable
{
    private const string OrderNumber = "ORD-1";
    private static readonly CurrentUser Ana = new("sub-ana", "ana", false);
    private static readonly CurrentUser Ben = new("sub-ben", "ben", false);
    private static readonly CurrentUser Admin = new("sub-admin", "admin1", true);

    private readonly DbContextOptions<AppDbContext> _dbOptions = new DbContextOptionsBuilder<AppDbContext>()
        .UseInMemoryDatabase($"test-{Guid.NewGuid()}").Options;
    private readonly AppDbContext _dbContext;
    private readonly StubCarrierHandler _carrier = new();
    private readonly OrderService _orderService;

    public OrderShippingTest()
    {
        _dbContext = new AppDbContext(_dbOptions);
        var http = new HttpClient(_carrier);
        var configuration = new ConfigurationBuilder().Build();
        var clock = new ClockGateway(http, configuration);
        _orderService = new OrderService(_dbContext, new ErpGateway(http, configuration), new TaxGateway(http, configuration),
            clock, new CouponService(_dbContext, clock), new PaymentGateway(http, configuration), new CarrierGateway(http, configuration),
            new ShipmentTracker(_dbContext, new CarrierGateway(http, configuration), NullLogger<ShipmentTracker>.Instance));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
        _carrier.Dispose();
        GC.SuppressFinalize(this);
    }

    [Fact]
    public async Task ShipOrder_SendsAPlacedOrderToTheCarrierAndShowsItsTrackingNumber()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");

        await _orderService.ShipOrderAsync(OrderNumber);

        var saved = await SavedOrder();
        Assert.Equal(OrderStatus.SHIPPED, saved.Status);
        Assert.Equal("TRK-000001", saved.TrackingNumber);
        Assert.Equal(1, _carrier.Calls);
    }

    [Theory]
    [InlineData(OrderStatus.SHIPPED)]
    [InlineData(OrderStatus.CANCELLED)]
    [InlineData(OrderStatus.DELIVERED)]
    public async Task ShipOrder_RefusesAnOrderThatIsNotPlacedWithoutAskingTheCarrier(OrderStatus status)
    {
        await SeedOrder(status);

        var ex = await Assert.ThrowsAsync<ValidationException>(() => _orderService.ShipOrderAsync(OrderNumber));

        Assert.Equal("Order cannot be shipped in its current status", ex.Message);
        Assert.Null(ex.FieldName);
        Assert.Equal(status, (await SavedOrder()).Status);
        Assert.Equal(0, _carrier.Calls);
    }

    [Fact]
    public async Task ShipOrder_LeavesTheOrderPlacedWhenTheCarrierIsUnavailable()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Answers(HttpStatusCode.ServiceUnavailable);

        await Assert.ThrowsAsync<CarrierUnavailableException>(() => _orderService.ShipOrderAsync(OrderNumber));

        var saved = await SavedOrder();
        Assert.Equal(OrderStatus.PLACED, saved.Status);
        Assert.Null(saved.TrackingNumber);
    }

    [Fact]
    public async Task ShipOrder_ReportsAnOrderThatDoesNotExist()
    {
        var ex = await Assert.ThrowsAsync<NotExistValidationException>(() => _orderService.ShipOrderAsync("ORD-999"));

        Assert.Equal("Order ORD-999 does not exist.", ex.Message);
        Assert.Equal(0, _carrier.Calls);
    }

    [Fact]
    public async Task ShipOrder_ACancelDuringTheCarrierCallWins()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        _carrier.Meanwhile(async () =>
        {
            await using var other = new AppDbContext(_dbOptions);
            (await other.Orders.SingleAsync(o => o.OrderNumber == OrderNumber)).Status = OrderStatus.CANCELLED;
            await other.SaveChangesAsync();
        });

        await Assert.ThrowsAsync<DbUpdateConcurrencyException>(() => _orderService.ShipOrderAsync(OrderNumber));

        var saved = await SavedOrder();
        Assert.Equal(OrderStatus.CANCELLED, saved.Status);
        Assert.Null(saved.TrackingNumber);
    }

    [Fact]
    public async Task GetOrder_ShowsTheTrackingNumber()
    {
        await SeedOrder(OrderStatus.DELIVERED, "TRK-000001");

        Assert.Equal("TRK-000001", (await _orderService.GetOrderAsync(OrderNumber, Ana)).TrackingNumber);
    }

    [Fact]
    public async Task GetOrder_AShippedOrderInTransitStaysShipped()
    {
        await SeedOrder(OrderStatus.SHIPPED, "TRK-000001");
        _carrier.Reports("IN_TRANSIT");

        Assert.Equal(OrderStatus.SHIPPED, (await _orderService.GetOrderAsync(OrderNumber, Ana)).Status);
        Assert.Equal(1, _carrier.Calls);
    }

    [Theory]
    [InlineData(OrderStatus.PLACED)]
    [InlineData(OrderStatus.CANCELLED)]
    [InlineData(OrderStatus.DELIVERED)]
    public async Task GetOrder_AnOrderThatIsNotOnItsWayIsNotAskedAbout(OrderStatus status)
    {
        await SeedOrder(status);

        Assert.Equal(status, (await _orderService.GetOrderAsync(OrderNumber, Ana)).Status);
        Assert.Equal(0, _carrier.Calls);
    }

    [Fact]
    public async Task GetOrder_ShowsTheStoredStatusWhenTheCarrierIsUnavailable()
    {
        await SeedOrder(OrderStatus.SHIPPED, "TRK-000001");
        _carrier.Answers(HttpStatusCode.ServiceUnavailable);

        var details = await _orderService.GetOrderAsync(OrderNumber, Ana);

        Assert.Equal(OrderStatus.SHIPPED, details.Status);
        Assert.Equal("TRK-000001", details.TrackingNumber);
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public async Task TrackOrder_TellsTheOwnerAndAnAdminWhereTheShipmentIs(bool asAdmin)
    {
        await SeedOrder(OrderStatus.SHIPPED, "TRK-000001");
        _carrier.Reports("IN_TRANSIT");

        var tracking = await _orderService.TrackOrderAsync(OrderNumber, asAdmin ? Admin : Ana);

        Assert.Equal("TRK-000001", tracking.TrackingNumber);
        Assert.Equal(CarrierShipmentStatus.IN_TRANSIT, tracking.Status);
    }

    [Fact]
    public async Task TrackOrder_AnotherCustomersOrderDoesNotExist()
    {
        await SeedOrder(OrderStatus.SHIPPED, "TRK-000001");

        await Assert.ThrowsAsync<NotExistValidationException>(() => _orderService.TrackOrderAsync(OrderNumber, Ben));

        Assert.Equal(0, _carrier.Calls);
    }

    [Fact]
    public async Task TrackOrder_ADeliveredShipmentIsKnownWithoutAskingTheCarrier()
    {
        await SeedOrder(OrderStatus.DELIVERED, "TRK-000001");

        Assert.Equal(CarrierShipmentStatus.DELIVERED, (await _orderService.TrackOrderAsync(OrderNumber, Ana)).Status);
        Assert.Equal(0, _carrier.Calls);
    }

    [Theory]
    [InlineData(OrderStatus.PLACED)]
    [InlineData(OrderStatus.CANCELLED)]
    [InlineData(OrderStatus.DELIVERED)]
    public async Task TrackOrder_RefusesAnOrderWithoutAShipment(OrderStatus status)
    {
        await SeedOrder(status);

        var ex = await Assert.ThrowsAsync<ValidationException>(() => _orderService.TrackOrderAsync(OrderNumber, Ana));

        Assert.Equal("Order has no shipment to track", ex.Message);
        Assert.Null(ex.FieldName);
        Assert.Equal(0, _carrier.Calls);
    }

    [Fact]
    public async Task TrackOrder_AnUnavailableCarrierIsReported()
    {
        await SeedOrder(OrderStatus.SHIPPED, "TRK-000001");
        _carrier.Answers(HttpStatusCode.ServiceUnavailable);

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(() => _orderService.TrackOrderAsync(OrderNumber, Ana));

        Assert.Equal(CarrierOperation.Tracking, ex.Operation);
        Assert.Equal(OrderStatus.SHIPPED, (await SavedOrder()).Status);
    }

    private async Task<Order> SavedOrder()
    {
        await using var db = new AppDbContext(_dbOptions);
        return await db.Orders.SingleAsync(o => o.OrderNumber == OrderNumber);
    }

    private async Task SeedOrder(OrderStatus status, string? trackingNumber = null)
    {
        await using var db = new AppDbContext(_dbOptions);
        db.Orders.Add(new Order
        {
            OrderNumber = OrderNumber,
            OrderTimestamp = new DateTime(2025, 6, 15, 10, 0, 0, DateTimeKind.Utc),
            Country = "US",
            Sku = "BOOK-123",
            Quantity = 1,
            UnitPrice = 10m,
            BasePrice = 10m,
            SubtotalPrice = 10m,
            TaxRate = 0.10m,
            TaxAmount = 1m,
            TotalPrice = 11m,
            Status = status,
            Owner = Ana.Subject,
            OwnerName = Ana.Username,
            TrackingNumber = trackingNumber
        });
        await db.SaveChangesAsync();
    }
}

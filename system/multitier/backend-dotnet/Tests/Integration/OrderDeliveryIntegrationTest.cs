using System.Net;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Backend.Core.Dtos;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Services;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;
using MyCompany.MyShop.Backend.Tests.Support;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Integration;

/// <summary>A delivery the carrier reports moves the order to DELIVERED (UC-015), against a real Postgres.</summary>
[Trait("Category", "Integration")]
public class OrderDeliveryIntegrationTest : AbstractIntegrationTest
{
    private const string OrderNumber = "ORD-1";
    private static readonly CurrentUser Customer = new("customer-sub", "customer1", false);

    private readonly StubCarrierHandler _carrier = new();

    [Fact]
    public async Task ViewingAnOrderTheCarrierDeliveredMovesItToDelivered()
    {
        await SeedShippedOrder();
        _carrier.Reports("DELIVERED");
        await using var db = NewDbContext();

        var details = await NewOrderService(db).GetOrderAsync(OrderNumber, Customer);

        Assert.Equal(OrderStatus.DELIVERED, details.Status);
        await AssertDeliveredOnce();
    }

    [Fact]
    public async Task TrackingAnOrderTheCarrierDeliveredMovesItToDelivered()
    {
        await SeedShippedOrder();
        _carrier.Reports("DELIVERED");
        await using var db = NewDbContext();

        var tracking = await NewOrderService(db).TrackOrderAsync(OrderNumber, Customer);

        Assert.Equal("TRK-000001", tracking.TrackingNumber);
        Assert.Equal(CarrierShipmentStatus.DELIVERED, tracking.Status);
        await AssertDeliveredOnce();
    }

    [Fact]
    public async Task ConcurrentViewsAllShowTheDeliveryAndNoneConflicts()
    {
        const int views = 8;
        await SeedShippedOrder();
        _carrier.Reports("DELIVERED");
        // Every view has read the order as SHIPPED before the first of them records the delivery.
        var arrived = 0;
        var allArrived = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        _carrier.Meanwhile(() =>
        {
            if (Interlocked.Increment(ref arrived) == views)
            {
                allArrived.SetResult();
            }

            return allArrived.Task;
        });

        var statuses = await Task.WhenAll(Enumerable.Range(0, views).Select(async _ =>
        {
            await using var db = NewDbContext();
            return (await NewOrderService(db).GetOrderAsync(OrderNumber, Customer)).Status;
        }));

        Assert.All(statuses, status => Assert.Equal(OrderStatus.DELIVERED, status));
        await AssertDeliveredOnce();
    }

    private OrderService NewOrderService(AppDbContext db)
    {
        var http = new HttpClient(_carrier);
        var config = new ConfigurationBuilder().Build();
        var clock = new ClockGateway(http, config);
        var carrier = new CarrierGateway(http, config);
        return new OrderService(db, new ErpGateway(http, config), new TaxGateway(http, config), clock,
            new CouponService(db, clock), new PaymentGateway(http, config), carrier,
            new ShipmentTracker(db, carrier, NullLogger<ShipmentTracker>.Instance));
    }

    private async Task AssertDeliveredOnce()
    {
        await using var db = NewDbContext();
        var saved = await db.Orders.SingleAsync(o => o.OrderNumber == OrderNumber);
        Assert.Equal(OrderStatus.DELIVERED, saved.Status);
        Assert.Equal("TRK-000001", saved.TrackingNumber);
        Assert.Equal(1, saved.Version);
    }

    private async Task SeedShippedOrder()
    {
        DbContext.Orders.Add(new Order
        {
            OrderNumber = OrderNumber,
            OrderTimestamp = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc),
            Country = "US",
            Sku = "BOOK-123",
            Quantity = 1,
            UnitPrice = 10.00m,
            BasePrice = 10.00m,
            SubtotalPrice = 10.00m,
            TaxRate = 0.1000m,
            TaxAmount = 1.00m,
            TotalPrice = 11.00m,
            Status = OrderStatus.SHIPPED,
            TrackingNumber = "TRK-000001",
            Owner = Customer.Subject,
            OwnerName = Customer.Username
        });
        await DbContext.SaveChangesAsync();
    }
}

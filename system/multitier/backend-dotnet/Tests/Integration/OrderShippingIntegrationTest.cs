using System.Net;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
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

/// <summary>Compensating a failed ship holds the order's row lock, against a real Postgres.</summary>
[Trait("Category", "Integration")]
public class OrderShippingIntegrationTest : AbstractIntegrationTest
{
    private const string OrderNumber = "ORD-1";

    private readonly StubCarrierHandler _carrier = new();

    [Fact]
    public async Task AShipSavingWhileTheShipmentIsCancelledWaitsAndThenFails()
    {
        await SeedPlacedOrder();
        _carrier.Ships("TRK-000001");
        await using var second = NewDbContext();
        Order? loadedBySecond = null;
        Task? secondSave = null;
        var secondWaited = false;
        _carrier.Meanwhile(async () => loadedBySecond = await second.Orders.SingleAsync(o => o.OrderNumber == OrderNumber));
        _carrier.MeanwhileCancelling(async () =>
        {
            loadedBySecond!.Status = OrderStatus.SHIPPED;
            loadedBySecond.TrackingNumber = "TRK-000001";
            secondSave = second.SaveChangesAsync();
            secondWaited = await Task.WhenAny(secondSave, Task.Delay(TimeSpan.FromSeconds(1))) != secondSave;
        });
        await using var first = NewDbContext(new FirstSaveFails());

        await Assert.ThrowsAsync<DbUpdateException>(() => NewOrderService(first).ShipOrderAsync(OrderNumber));

        Assert.True(secondWaited);
        await Assert.ThrowsAsync<DbUpdateConcurrencyException>(() => secondSave!);
        await using var db = NewDbContext();
        var saved = await db.Orders.SingleAsync(o => o.OrderNumber == OrderNumber);
        Assert.Equal(OrderStatus.PLACED, saved.Status);
        Assert.Null(saved.TrackingNumber);
        Assert.Equal(1, saved.Version);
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

    private async Task SeedPlacedOrder()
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
            Status = OrderStatus.PLACED
        });
        await DbContext.SaveChangesAsync();
    }

    private sealed class FirstSaveFails : SaveChangesInterceptor
    {
        private bool _failed;

        public override ValueTask<InterceptionResult<int>> SavingChangesAsync(DbContextEventData eventData,
            InterceptionResult<int> result, CancellationToken cancellationToken = default)
        {
            if (_failed)
            {
                return ValueTask.FromResult(result);
            }

            _failed = true;
            throw new DbUpdateException("The connection dropped");
        }
    }
}

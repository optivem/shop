using System.Net;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.EntityFrameworkCore.Storage;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging;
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
        // An explicit root: a context with its own interceptors still sees the same orders.
        .UseInMemoryDatabase($"test-{Guid.NewGuid()}", new InMemoryDatabaseRoot())
        .ConfigureWarnings(w => w.Ignore(InMemoryEventId.TransactionIgnoredWarning)).Options;
    private readonly AppDbContext _dbContext;
    private readonly StubCarrierHandler _carrier = new();
    private readonly OrderService _orderService;

    public OrderShippingTest()
    {
        _dbContext = new AppDbContext(_dbOptions);
        _orderService = NewOrderService(_dbContext);
    }

    private OrderService NewOrderService(AppDbContext dbContext, ILogger<OrderService>? logger = null)
    {
        var http = new HttpClient(_carrier);
        var configuration = new ConfigurationBuilder().Build();
        var clock = new ClockGateway(http, configuration);
        return new OrderService(dbContext, new ErpGateway(http, configuration), new TaxGateway(http, configuration),
            clock, new CouponService(dbContext, clock), new PaymentGateway(http, configuration), new CarrierGateway(http, configuration),
            new ShipmentTracker(dbContext, new CarrierGateway(http, configuration), NullLogger<ShipmentTracker>.Instance), logger);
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
        Assert.Equal(["POST /carrier/api/shipments/TRK-000001/cancel"], _carrier.Cancellations);
    }

    [Fact]
    public async Task ShipOrder_ADoubleShipKeepsTheSharedShipment()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        _carrier.Meanwhile(async () =>
        {
            await using var other = new AppDbContext(_dbOptions);
            var order = await other.Orders.SingleAsync(o => o.OrderNumber == OrderNumber);
            order.Status = OrderStatus.SHIPPED;
            order.TrackingNumber = "TRK-000001";
            await other.SaveChangesAsync();
        });

        await Assert.ThrowsAsync<DbUpdateConcurrencyException>(() => _orderService.ShipOrderAsync(OrderNumber));

        Assert.Equal("TRK-000001", (await SavedOrder()).TrackingNumber);
        Assert.Empty(_carrier.Cancellations);
    }

    [Theory]
    [InlineData(HttpStatusCode.OK)]
    [InlineData(HttpStatusCode.ServiceUnavailable)]
    public async Task ShipOrder_AFailedSaveCancelsTheShipmentAndReportsTheSaveError(HttpStatusCode cancelStatus)
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        _carrier.CancelStatus = cancelStatus;
        var saveError = new DbUpdateException("The database is gone");
        await using var failing = FailingContext(new FailingSave(saveError));

        var ex = await Assert.ThrowsAsync<DbUpdateException>(() => NewOrderService(failing).ShipOrderAsync(OrderNumber));

        Assert.Same(saveError, ex);
        Assert.Equal(OrderStatus.PLACED, (await SavedOrder()).Status);
        Assert.Equal(["POST /carrier/api/shipments/TRK-000001/cancel"], _carrier.Cancellations);
    }

    [Fact]
    public async Task ShipOrder_AShipStillSavingWhileTheShipmentIsCancelledCannotKeepIt()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        await using var second = new AppDbContext(_dbOptions);
        Order? loadedBySecond = null;
        System.Exception? secondError = null;
        _carrier.Meanwhile(async () => loadedBySecond = await second.Orders.SingleAsync(o => o.OrderNumber == OrderNumber));
        _carrier.MeanwhileCancelling(async () =>
        {
            loadedBySecond!.Status = OrderStatus.SHIPPED;
            loadedBySecond.TrackingNumber = "TRK-000001";
            secondError = await Record.ExceptionAsync(() => second.SaveChangesAsync());
        });
        await using var failing = FailingContext(new FailingSave(new DbUpdateException("The connection dropped")));

        await Assert.ThrowsAsync<DbUpdateException>(() => NewOrderService(failing).ShipOrderAsync(OrderNumber));

        Assert.IsType<DbUpdateConcurrencyException>(secondError);
        var saved = await SavedOrder();
        Assert.Equal(OrderStatus.PLACED, saved.Status);
        Assert.Null(saved.TrackingNumber);
    }

    [Fact]
    public async Task ShipOrder_AnOrderThatCannotBeReadKeepsTheShipmentAndLogsIt()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        var saveError = new DbUpdateException("The database is gone");
        await using var failing = FailingContext(new FailingSave(saveError) { AndEveryReadAfterIt = true });
        var logger = new ErrorLog();

        var ex = await Assert.ThrowsAsync<DbUpdateException>(
            () => NewOrderService(failing, logger).ShipOrderAsync(OrderNumber));

        Assert.Same(saveError, ex);
        Assert.Empty(_carrier.Cancellations);
        var error = Assert.Single(logger.Errors);
        Assert.Contains("TRK-000001", error);
        Assert.Contains(OrderNumber, error);
    }

    private AppDbContext FailingContext(FailingSave failure) =>
        new(new DbContextOptionsBuilder<AppDbContext>(_dbOptions).AddInterceptors(failure).Options);

    [Fact]
    public async Task ShipOrder_ATimeoutIsAskedAgainWithTheSameKeyAndShipsOnce()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.Ships("TRK-000001");
        _carrier.TimesOut(1);

        await _orderService.ShipOrderAsync(OrderNumber);

        Assert.Equal("TRK-000001", (await SavedOrder()).TrackingNumber);
        var create = ("POST /carrier/api/shipments", (string?)OrderNumber);
        Assert.Equal([create, create], _carrier.Requests);
    }

    [Fact]
    public async Task ShipOrder_ASecondTimeoutIsReportedAndTheOrderStaysPlaced()
    {
        await SeedOrder(OrderStatus.PLACED);
        _carrier.TimesOut(2);

        var ex = await Assert.ThrowsAsync<CarrierUnavailableException>(() => _orderService.ShipOrderAsync(OrderNumber));

        Assert.Equal(CarrierOperation.Shipping, ex.Operation);
        Assert.Equal(OrderStatus.PLACED, (await SavedOrder()).Status);
        Assert.Equal(2, _carrier.Calls);
    }

    /// <summary>The first save fails; optionally every order read after it fails too.</summary>
    private sealed class FailingSave(System.Exception error) : SaveChangesInterceptor, IMaterializationInterceptor
    {
        private bool _failed;

        public bool AndEveryReadAfterIt { get; init; }

        public override ValueTask<InterceptionResult<int>> SavingChangesAsync(DbContextEventData eventData,
            InterceptionResult<int> result, CancellationToken cancellationToken = default)
        {
            if (_failed)
            {
                return ValueTask.FromResult(result);
            }

            _failed = true;
            throw error;
        }

        public InterceptionResult<object> CreatingInstance(MaterializationInterceptionData materializationData,
            InterceptionResult<object> result) =>
            _failed && AndEveryReadAfterIt ? throw new TimeoutException("The database is gone") : result;
    }

    private sealed class ErrorLog : ILogger<OrderService>
    {
        public List<string> Errors { get; } = [];

        public IDisposable? BeginScope<TState>(TState state) where TState : notnull => null;

        public bool IsEnabled(LogLevel logLevel) => true;

        public void Log<TState>(LogLevel logLevel, EventId eventId, TState state, System.Exception? exception,
            Func<TState, System.Exception?, string> formatter)
        {
            if (logLevel == LogLevel.Error)
            {
                Errors.Add(formatter(state, exception));
            }
        }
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

using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using Moq;
using MyCompany.MyShop.Backend.Core.Dtos;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Outbox;
using MyCompany.MyShop.Backend.Core.Services;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit.Outbox;

/// <summary>Placing an order writes its OrderPlaced event to the outbox, in the order's transaction.</summary>
public class OrderPlacedOutboxTest : IDisposable
{
    private static readonly DateTime PlacedAt = new(2025, 6, 15, 10, 0, 0, DateTimeKind.Utc);
    private static readonly CurrentUser Alice = new("sub-alice", "alice", false);

    private readonly AppDbContext _dbContext;
    private readonly OrderService _service;

    public OrderPlacedOutboxTest()
    {
        var config = new Mock<IConfiguration>();
        var httpClient = new HttpClient();

        _dbContext = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase($"test-{Guid.NewGuid()}")
            .ConfigureWarnings(w => w.Ignore(InMemoryEventId.TransactionIgnoredWarning))
            .Options);

        var clock = new Mock<ClockGateway>(httpClient, config.Object);
        clock.Setup(g => g.GetCurrentTimeAsync()).ReturnsAsync(PlacedAt);
        var erp = new Mock<ErpGateway>(httpClient, config.Object);
        erp.Setup(g => g.GetProductDetailsAsync("BOOK-123")).ReturnsAsync(new ErpProductDetailsResponse { Price = 10.00m });
        erp.Setup(g => g.GetPromotionDetailsAsync())
            .ReturnsAsync(new ErpGetPromotionResponse { PromotionActive = false, Discount = 1m });
        var tax = new Mock<TaxGateway>(httpClient, config.Object);
        tax.Setup(g => g.GetTaxDetailsAsync("US")).ReturnsAsync(new TaxDetailsResponse { TaxRate = 0.10m });
        var coupons = new Mock<CouponService>(_dbContext, clock.Object);
        coupons.Setup(s => s.GetDiscountAsync(null)).ReturnsAsync(0m);

        var payment = new Mock<PaymentGateway>(httpClient, config.Object);
        payment.Setup(g => g.PayAsync(It.IsAny<decimal>(), It.IsAny<string>()))
            .ReturnsAsync(new PaymentPayResponse { Status = PaymentPayResponse.Approved, PaymentReference = "PAY-000001" });

        _service = new OrderService(_dbContext, erp.Object, tax.Object, clock.Object, coupons.Object, payment.Object,
            new CarrierGateway(httpClient, config.Object),
            new ShipmentTracker(_dbContext, new CarrierGateway(httpClient, config.Object), NullLogger<ShipmentTracker>.Instance));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
        GC.SuppressFinalize(this);
    }

    [Fact]
    public async Task PlaceOrder_WritesAnUnsentOrderPlacedEventForTheOrder()
    {
        var response = await _service.PlaceOrderAsync(new PlaceOrderRequest { Sku = "BOOK-123", Quantity = 2, Country = "US" }, Alice);

        var outboxEvent = await _dbContext.OutboxEvents.SingleAsync();
        Assert.Equal(OrderPlaced.EventType, outboxEvent.EventType);
        Assert.Equal(OrderPlaced.AggregateType, outboxEvent.AggregateType);
        Assert.Equal(response.OrderNumber, outboxEvent.AggregateId);
        Assert.Null(outboxEvent.SentAt);
        Assert.Equal(0, outboxEvent.Attempts);
        var placed = outboxEvent.ReadPayload<OrderPlaced>();
        Assert.Equal(response.OrderNumber, placed.OrderNumber);
        Assert.Equal("BOOK-123", placed.Sku);
        Assert.Equal(2, placed.Quantity);
        Assert.Equal((await _dbContext.Orders.SingleAsync()).TotalPrice, placed.TotalPrice);
    }

    [Fact]
    public async Task PlaceOrder_TheEventCarriesTheOrderTimeAsItsOccurredAt()
    {
        var response = await _service.PlaceOrderAsync(new PlaceOrderRequest { Sku = "BOOK-123", Quantity = 1, Country = "US" }, Alice);

        var message = OrderPlacedKafkaHandler.ToMessage(await _dbContext.OutboxEvents.SingleAsync());

        Assert.Equal(response.OrderNumber, message.Key);
        Assert.Contains("\"occurredAt\":\"2025-06-15T10:00:00Z\"", message.Value);
    }
}

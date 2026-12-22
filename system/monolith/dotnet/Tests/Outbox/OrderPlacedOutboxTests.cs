using System.Net;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Monolith.Core.Dtos;
using MyCompany.MyShop.Monolith.Core.Outbox;
using MyCompany.MyShop.Monolith.Core.Services;
using MyCompany.MyShop.Monolith.Core.Services.External;
using MyCompany.MyShop.Monolith.Data;
using Xunit;

namespace MyCompany.MyShop.Monolith.Tests.Outbox;

/// <summary>Placing an order writes its OrderPlaced event to the outbox, in the order's transaction.</summary>
public class OrderPlacedOutboxTests : IDisposable
{
    private static readonly CurrentUser Ana = new("sub-ana", "ana", false, "ana@example.com", "Ana", "Novak");

    private readonly AppDbContext _dbContext;
    private readonly OrderService _orderService;

    public OrderPlacedOutboxTests()
    {
        _dbContext = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase($"test-{Guid.NewGuid()}")
            .ConfigureWarnings(w => w.Ignore(InMemoryEventId.TransactionIgnoredWarning))
            .Options);

        var externalSystems = new StubErpHandler()
            .Returns("/api/products/BOOK-123", HttpStatusCode.OK, "{\"id\":\"BOOK-123\",\"price\":10.00}")
            .Returns("/api/promotion", HttpStatusCode.OK, "{\"promotionActive\":false,\"discount\":1.0}")
            .Returns("/api/time", HttpStatusCode.OK, "{\"time\":\"2025-06-15T10:00:00Z\"}")
            .Returns("/api/countries/US", HttpStatusCode.OK, "{\"id\":\"US\",\"countryName\":\"USA\",\"taxRate\":0.10}");
        externalSystems.Returns("/api/payments", HttpStatusCode.OK, "{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-000001\"}");
        var http = new HttpClient(externalSystems);
        var configuration = new ConfigurationBuilder().Build();
        var clock = new ClockGateway(http, configuration);

        _orderService = new OrderService(_dbContext, new ErpGateway(http, configuration), new TaxGateway(http, configuration),
            clock, new CouponService(_dbContext, clock), new PaymentGateway(http, configuration), new CarrierGateway(http, configuration),
            new ShipmentTracker(_dbContext, new CarrierGateway(http, configuration), NullLogger<ShipmentTracker>.Instance));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
        GC.SuppressFinalize(this);
    }

    [Fact]
    public async Task PlaceOrder_WritesAnUnsentOrderPlacedEventForTheOrder()
    {
        var response = await _orderService.PlaceOrderAsync(new PlaceOrderRequest { Sku = "BOOK-123", Quantity = 2, Country = "US" }, Ana);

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
        var response = await _orderService.PlaceOrderAsync(new PlaceOrderRequest { Sku = "BOOK-123", Quantity = 1, Country = "US" }, Ana);

        var message = OrderPlacedKafkaHandler.ToMessage(await _dbContext.OutboxEvents.SingleAsync());

        Assert.Equal(response.OrderNumber, message.Key);
        var placedAt = (await _dbContext.Orders.SingleAsync()).OrderTimestamp;
        Assert.Contains($"\"occurredAt\":\"{OrderPlacedKafkaHandler.FormatOccurredAt(placedAt)}\"", message.Value);
    }
}

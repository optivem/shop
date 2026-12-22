using System.Net;
using System.Text;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using MyCompany.MyShop.Monolith.Core.Dtos;
using MyCompany.MyShop.Monolith.Core.Exceptions;
using MyCompany.MyShop.Monolith.Core.Services;
using MyCompany.MyShop.Monolith.Core.Services.External;
using MyCompany.MyShop.Monolith.Data;
using Xunit;

namespace MyCompany.MyShop.Monolith.Tests;

/// <summary>
/// Payment at checkout (UC-001 BR-13): the real order service over an in-memory database takes the order's total
/// through the payment provider before the order is stored, with every external system answered over HTTP.
/// </summary>
public class OrderPaymentTests : IDisposable
{
    private static readonly CurrentUser Ana = new("sub-ana", "ana", false, "ana@example.com", "Ana", "Novak");

    private readonly AppDbContext _dbContext;
    private readonly PaymentProvider _payment = new();
    private readonly OrderService _orderService;

    public OrderPaymentTests()
    {
        _dbContext = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase($"test-{Guid.NewGuid()}")
            .ConfigureWarnings(w => w.Ignore(InMemoryEventId.TransactionIgnoredWarning))
            .Options);

        var externalSystems = new StubErpHandler()
            .Returns("/api/products/BOOK-123", HttpStatusCode.OK, "{\"id\":\"BOOK-123\",\"price\":10.00,\"availableQuantity\":5}")
            .Returns("/api/products/FREE-1", HttpStatusCode.OK, "{\"id\":\"FREE-1\",\"price\":0.00,\"availableQuantity\":5}")
            .Returns("/api/promotion", HttpStatusCode.OK, "{\"promotionActive\":false,\"discount\":1.0}")
            .Returns("/api/time", HttpStatusCode.OK, "{\"time\":\"2025-06-15T10:00:00Z\"}")
            .Returns("/api/countries/US", HttpStatusCode.OK, "{\"id\":\"US\",\"countryName\":\"USA\",\"taxRate\":0.10}");
        var http = new HttpClient(externalSystems);
        var configuration = new ConfigurationBuilder().Build();
        var clock = new ClockGateway(http, configuration);

        _orderService = new OrderService(_dbContext, new ErpGateway(http, configuration), new TaxGateway(http, configuration),
            clock, new CouponService(_dbContext, clock), new PaymentGateway(new HttpClient(_payment), configuration),
            new CarrierGateway(http, configuration),
            new ShipmentTracker(_dbContext, new CarrierGateway(http, configuration), NullLogger<ShipmentTracker>.Instance));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
        _payment.Dispose();
        GC.SuppressFinalize(this);
    }

    private static PlaceOrderRequest Request(string sku = "BOOK-123", string? paymentToken = null) =>
        new() { Sku = sku, Quantity = 2, Country = "US", PaymentToken = paymentToken };

    [Fact]
    public async Task PlaceOrder_TakesTheTotalAndStoresThePaymentReference()
    {
        _payment.Answers(HttpStatusCode.OK, "{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-42\"}");

        var response = await _orderService.PlaceOrderAsync(Request(paymentToken: "tok_visa"), Ana);

        Assert.Contains("\"amount\":22.00", _payment.LastBody);
        Assert.Contains("\"paymentToken\":\"tok_visa\"", _payment.LastBody);
        Assert.Equal("PAY-42", (await _orderService.GetOrderAsync(response.OrderNumber, Ana)).PaymentReference);
    }

    [Fact]
    public async Task PlaceOrder_WithoutATokenPaysWithTheDefaultToken()
    {
        _payment.Answers(HttpStatusCode.OK, "{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-43\"}");

        await _orderService.PlaceOrderAsync(Request(), Ana);

        Assert.Contains($"\"paymentToken\":\"{OrderService.DefaultPaymentToken}\"", _payment.LastBody);
    }

    [Fact]
    public async Task PlaceOrder_AFreeOrderTakesNoPayment()
    {
        var response = await _orderService.PlaceOrderAsync(Request(sku: "FREE-1"), Ana);

        Assert.Equal(0, _payment.Calls);
        Assert.Null((await _orderService.GetOrderAsync(response.OrderNumber, Ana)).PaymentReference);
    }

    [Fact]
    public async Task PlaceOrder_ADeclinedPaymentFailsTheOrderAndStoresNothing()
    {
        _payment.Answers(HttpStatusCode.OK, "{\"status\":\"DECLINED\",\"reason\":\"Card declined\"}");

        var ex = await Assert.ThrowsAsync<ValidationException>(() => _orderService.PlaceOrderAsync(Request(paymentToken: "tok_declined"), Ana));

        Assert.Equal("Payment was declined", ex.Message);
        Assert.Null(ex.FieldName);
        Assert.Empty(_dbContext.Orders);
    }

    [Fact]
    public async Task PlaceOrder_AnUnavailableProviderFailsTheOrderAndStoresNothing()
    {
        _payment.Answers(HttpStatusCode.ServiceUnavailable, "{}");

        await Assert.ThrowsAsync<PaymentUnavailableException>(() => _orderService.PlaceOrderAsync(Request(paymentToken: "tok_unavailable"), Ana));

        Assert.Empty(_dbContext.Orders);
    }

    /// <summary>The payment provider: answers every call with the scripted status and body, and records what it was sent.</summary>
    private sealed class PaymentProvider : HttpMessageHandler
    {
        private HttpStatusCode _status = HttpStatusCode.OK;
        private string _body = "{\"status\":\"APPROVED\",\"paymentReference\":\"PAY-1\"}";

        public int Calls { get; private set; }
        public string LastBody { get; private set; } = string.Empty;

        public void Answers(HttpStatusCode status, string body)
        {
            _status = status;
            _body = body;
        }

        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            Calls++;
            LastBody = request.Content == null ? string.Empty : await request.Content.ReadAsStringAsync(cancellationToken);
            return new HttpResponseMessage(_status) { Content = new StringContent(_body, Encoding.UTF8, "application/json") };
        }
    }
}

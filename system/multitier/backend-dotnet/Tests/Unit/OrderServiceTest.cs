using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using Moq;
using MyCompany.MyShop.Backend.Core.Dtos;
using MyCompany.MyShop.Backend.Core.Dtos.External;
using MyCompany.MyShop.Backend.Core.Entities;
using MyCompany.MyShop.Backend.Core.Exceptions;
using MyCompany.MyShop.Backend.Core.Services;
using MyCompany.MyShop.Backend.Core.Services.External;
using MyCompany.MyShop.Backend.Data;
using Xunit;

namespace MyCompany.MyShop.Backend.Tests.Unit;

public class OrderServiceTest : IDisposable
{
    private static readonly DateTime NormalTime = new(2025, 6, 15, 10, 0, 0, DateTimeKind.Utc);
    private static readonly DateTime Dec31YearEndBlackout = new(2025, 12, 31, 23, 59, 0, DateTimeKind.Utc);
    private static readonly DateTime Dec31CancelBlackout = new(2025, 12, 31, 22, 15, 0, DateTimeKind.Utc);

    private static readonly CurrentUser Alice = new("sub-alice", "alice", false);
    private static readonly CurrentUser Bob = new("sub-bob", "bob", false);
    private static readonly CurrentUser Admin = new("sub-admin", "admin1", true);

    private readonly AppDbContext _dbContext;
    private readonly Mock<ClockGateway> _clockMock;
    private readonly Mock<ErpGateway> _erpMock;
    private readonly Mock<TaxGateway> _taxMock;
    private readonly Mock<CouponService> _couponMock;
    private readonly Mock<PaymentGateway> _paymentMock;
    private readonly OrderService _service;

    public OrderServiceTest()
    {
        var config = new Mock<IConfiguration>();
        var httpClient = new HttpClient();

        _dbContext = new AppDbContext(new DbContextOptionsBuilder<AppDbContext>()
            .UseInMemoryDatabase($"test-{Guid.NewGuid()}")
            .ConfigureWarnings(w => w.Ignore(Microsoft.EntityFrameworkCore.Diagnostics.InMemoryEventId.TransactionIgnoredWarning))
            .Options);

        _clockMock = new Mock<ClockGateway>(httpClient, config.Object);
        _erpMock = new Mock<ErpGateway>(httpClient, config.Object);
        _taxMock = new Mock<TaxGateway>(httpClient, config.Object);
        _couponMock = new Mock<CouponService>(_dbContext, _clockMock.Object);
        _paymentMock = new Mock<PaymentGateway>(httpClient, config.Object);
        // Every placed order takes a payment: approved unless a test sets up another answer.
        _paymentMock.Setup(g => g.PayAsync(It.IsAny<decimal>(), It.IsAny<string>()))
            .ReturnsAsync(new PaymentPayResponse { Status = PaymentPayResponse.Approved, PaymentReference = "PAY-000001" });

        _service = new OrderService(_dbContext, _erpMock.Object, _taxMock.Object, _clockMock.Object, _couponMock.Object,
            _paymentMock.Object, new CarrierGateway(httpClient, config.Object),
            new ShipmentTracker(_dbContext, new CarrierGateway(httpClient, config.Object), NullLogger<ShipmentTracker>.Instance));
    }

    public void Dispose()
    {
        _dbContext.Dispose();
        GC.SuppressFinalize(this);
    }

    [Fact]
    public async Task PlaceOrder_ReturnsOrderNumberStartingWithOrd()
    {
        GivenNormalTime();
        GivenProductExists("BOOK-123", 10.00m);
        GivenNoPromotion();
        GivenNoDiscount();
        GivenTaxRate("US", 0.10m);

        var response = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice);

        Assert.StartsWith("ORD-", response.OrderNumber);
        await AssertSavedOrder(response);
    }

    [Fact]
    public async Task PlaceOrder_ThrowsWhenOrderedOnYearEndBlackout()
    {
        _clockMock.Setup(g => g.GetCurrentTimeAsync()).ReturnsAsync(Dec31YearEndBlackout);

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 1, "US"), Alice));

        Assert.Contains("December 31", ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_ThrowsWhenQuantityIsAboveTheStock()
    {
        GivenNormalTime();
        _erpMock.Setup(g => g.GetProductDetailsAsync("BOOK-123"))
            .ReturnsAsync(new ErpProductDetailsResponse { Price = 10.00m, AvailableQuantity = 2 });

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 3, "US"), Alice));

        Assert.Equal("quantity", ex.FieldName);
        Assert.Equal("Only 2 units are in stock", ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_ThrowsWhenQuantityIsAboveAStockOfOne()
    {
        GivenNormalTime();
        _erpMock.Setup(g => g.GetProductDetailsAsync("BOOK-123"))
            .ReturnsAsync(new ErpProductDetailsResponse { Price = 10.00m, AvailableQuantity = 1 });

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 3, "US"), Alice));

        Assert.Equal("Only 1 unit is in stock", ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_ThrowsWhenSkuUnknown()
    {
        GivenNormalTime();
        _erpMock.Setup(g => g.GetProductDetailsAsync("UNKNOWN")).ReturnsAsync((ErpProductDetailsResponse?)null);

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("UNKNOWN", 1, "US"), Alice));

        Assert.Equal("sku", ex.FieldName);
    }

    [Fact]
    public async Task PlaceOrder_ThrowsWhenCountryUnknown()
    {
        GivenNormalTime();
        GivenProductExists("BOOK-123", 10.00m);
        GivenNoPromotion();
        GivenNoDiscount();
        _taxMock.Setup(g => g.GetTaxDetailsAsync("XX")).ReturnsAsync((TaxDetailsResponse?)null);

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 1, "XX"), Alice));

        Assert.Equal("country", ex.FieldName);
    }

    [Fact]
    public async Task DeliverOrder_TransitionsStatusToDelivered()
    {
        await SeedOrder("ORD-001", OrderStatus.PLACED);

        await _service.DeliverOrderAsync("ORD-001");

        var saved = await _dbContext.Orders.FirstAsync(o => o.OrderNumber == "ORD-001");
        Assert.Equal(OrderStatus.DELIVERED, saved.Status);
    }

    [Fact]
    public async Task DeliverOrder_ThrowsWhenOrderNotFound()
    {
        await Assert.ThrowsAsync<NotExistValidationException>(
            () => _service.DeliverOrderAsync("ORD-999"));
    }

    [Fact]
    public async Task DeliverOrder_ThrowsWhenOrderAlreadyDelivered()
    {
        await SeedOrder("ORD-001", OrderStatus.DELIVERED);

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.DeliverOrderAsync("ORD-001"));

        Assert.Contains("cannot be delivered", ex.Message);
    }

    [Fact]
    public async Task CancelOrder_TransitionsStatusToCancelled()
    {
        GivenNormalTime();
        await SeedOrder("ORD-001", OrderStatus.PLACED, "sub-alice", "alice");

        await _service.CancelOrderAsync("ORD-001", Alice);

        var saved = await _dbContext.Orders.FirstAsync(o => o.OrderNumber == "ORD-001");
        Assert.Equal(OrderStatus.CANCELLED, saved.Status);
    }

    [Fact]
    public async Task CancelOrder_ThrowsDuringDecember31CancellationBlackout()
    {
        _clockMock.Setup(g => g.GetCurrentTimeAsync()).ReturnsAsync(Dec31CancelBlackout);

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.CancelOrderAsync("ORD-001", Alice));

        Assert.Contains("December 31", ex.Message);
    }

    [Fact]
    public async Task CancelOrder_ThrowsWhenOrderAlreadyCancelled()
    {
        GivenNormalTime();
        await SeedOrder("ORD-001", OrderStatus.CANCELLED, "sub-alice", "alice");

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.CancelOrderAsync("ORD-001", Alice));

        Assert.Contains("already been cancelled", ex.Message);
    }

    [Fact]
    public async Task CancelOrder_ThrowsWhenOrderIsDelivered()
    {
        GivenNormalTime();
        await SeedOrder("ORD-001", OrderStatus.DELIVERED, "sub-alice", "alice");

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.CancelOrderAsync("ORD-001", Alice));

        Assert.Contains("cannot be cancelled in its current status", ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_RecordsOwnerFromCaller()
    {
        GivenNormalTime();
        GivenProductExists("BOOK-123", 10.00m);
        GivenNoPromotion();
        GivenNoDiscount();
        GivenTaxRate("US", 0.10m);

        await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice);

        var saved = await _dbContext.Orders.FirstAsync();
        Assert.Equal("sub-alice", saved.Owner);
        Assert.Equal("alice", saved.OwnerName);
    }

    [Fact]
    public async Task BrowseOrderHistory_CustomerSeesOnlyOwnOrders()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");
        await SeedOrder("ORD-B", OrderStatus.PLACED, "sub-bob", "bob");
        await SeedOrder("ORD-LEGACY", OrderStatus.PLACED);

        var response = await _service.BrowseOrderHistoryAsync(null, Alice);

        Assert.Equal(["ORD-A"], response.Orders.Select(o => o.OrderNumber));
    }

    [Fact]
    public async Task BrowseOrderHistory_AdminSeesAllOrdersWithCustomer()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");
        await SeedOrder("ORD-LEGACY", OrderStatus.PLACED);

        var response = await _service.BrowseOrderHistoryAsync(null, Admin);

        Assert.Equal(2, response.Orders.Count);
        Assert.Equal("alice", response.Orders.Single(o => o.OrderNumber == "ORD-A").Customer);
        Assert.Null(response.Orders.Single(o => o.OrderNumber == "ORD-LEGACY").Customer);
    }

    [Fact]
    public async Task BrowseCustomers_ListsTheUsernamesThatHavePlacedOrdersOnceEachFromAToZ()
    {
        await SeedOrder("ORD-001", OrderStatus.PLACED, "sub-carol", "carol");
        await SeedOrder("ORD-002", OrderStatus.PLACED, "sub-alice", "alice");
        await SeedOrder("ORD-003", OrderStatus.PLACED, "sub-carol", "carol");
        await SeedOrder("ORD-LEGACY", OrderStatus.PLACED);

        var customers = await _service.BrowseCustomersAsync();

        Assert.Equal(["alice", "carol"], customers);
    }

    [Fact]
    public async Task GetOrder_ReturnsOwnOrder()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        var response = await _service.GetOrderAsync("ORD-A", Alice);

        Assert.Equal("ORD-A", response.OrderNumber);
    }

    [Fact]
    public async Task GetOrder_ThrowsNotExistForAnotherCustomersOrder()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        var ex = await Assert.ThrowsAsync<NotExistValidationException>(
            () => _service.GetOrderAsync("ORD-A", Bob));

        Assert.Equal("Order ORD-A does not exist.", ex.Message);
    }

    [Fact]
    public async Task GetOrder_AdminCanViewAnyOrderIncludingLegacy()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");
        await SeedOrder("ORD-LEGACY", OrderStatus.PLACED);

        Assert.Equal("ORD-A", (await _service.GetOrderAsync("ORD-A", Admin)).OrderNumber);
        Assert.Equal("ORD-LEGACY", (await _service.GetOrderAsync("ORD-LEGACY", Admin)).OrderNumber);
    }

    [Fact]
    public async Task GetOrder_ThrowsNotExistForCustomerOnLegacyOrder()
    {
        await SeedOrder("ORD-LEGACY", OrderStatus.PLACED);

        await Assert.ThrowsAsync<NotExistValidationException>(
            () => _service.GetOrderAsync("ORD-LEGACY", Alice));
    }

    [Fact]
    public async Task CancelOrder_ThrowsNotExistForAnotherCustomersOrder()
    {
        GivenNormalTime();
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        await Assert.ThrowsAsync<NotExistValidationException>(
            () => _service.CancelOrderAsync("ORD-A", Bob));

        var saved = await _dbContext.Orders.FirstAsync(o => o.OrderNumber == "ORD-A");
        Assert.Equal(OrderStatus.PLACED, saved.Status);
    }

    [Fact]
    public async Task CancelOrder_AdminCanCancelAnyOrder()
    {
        GivenNormalTime();
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        await _service.CancelOrderAsync("ORD-A", Admin);

        var saved = await _dbContext.Orders.FirstAsync(o => o.OrderNumber == "ORD-A");
        Assert.Equal(OrderStatus.CANCELLED, saved.Status);
    }

    [Fact]
    public async Task PlaceOrder_WithoutIdempotencyKeyPlacesAnOrderPerCall()
    {
        GivenAnOrderCanBePlaced();

        var first = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice);
        var second = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "  ");

        Assert.NotEqual(first.OrderNumber, second.OrderNumber);
        Assert.Equal(2, await _dbContext.Orders.CountAsync());
        Assert.Equal(0, await _dbContext.IdempotencyKeys.CountAsync());
    }

    [Fact]
    public async Task PlaceOrder_ReplayWithSameKeyAndRequestReturnsTheStoredOrder()
    {
        GivenAnOrderCanBePlaced();

        var first = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "key-1");
        var replay = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "key-1");

        Assert.Equal(first.OrderNumber, replay.OrderNumber);
        Assert.Equal(1, await _dbContext.Orders.CountAsync());
        var stored = await _dbContext.IdempotencyKeys.SingleAsync();
        Assert.Equal("sub-alice", stored.Owner);
        Assert.Equal(201, stored.ResponseStatus);
    }

    [Fact]
    public async Task PlaceOrder_ReplayDoesNotRedeemTheCouponAgain()
    {
        GivenAnOrderCanBePlaced();
        _couponMock.Setup(c => c.GetDiscountAsync("SAVE10")).ReturnsAsync(0.10m);
        var request = BuildRequest("BOOK-123", 2, "US");
        request.CouponCode = "SAVE10";

        await _service.PlaceOrderAsync(request, Alice, "key-1");
        await _service.PlaceOrderAsync(request, Alice, "key-1");

        _couponMock.Verify(c => c.IncrementUsageCountAsync("SAVE10"), Times.Once);
    }

    [Fact]
    public async Task PlaceOrder_SameKeyWithDifferentRequestIsRejected()
    {
        GivenAnOrderCanBePlaced();
        await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "key-1");

        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 3, "US"), Alice, "key-1"));

        Assert.Null(ex.FieldName);
        Assert.Equal("Idempotency-Key has already been used with a different request", ex.Message);
        Assert.Equal(1, await _dbContext.Orders.CountAsync());
    }

    [Fact]
    public async Task PlaceOrder_SameKeyFromAnotherCustomerIsAnotherOrder()
    {
        GivenAnOrderCanBePlaced();

        var alices = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "key-1");
        var bobs = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Bob, "key-1");

        Assert.NotEqual(alices.OrderNumber, bobs.OrderNumber);
        Assert.Equal(2, await _dbContext.Orders.CountAsync());
    }

    [Fact]
    public async Task PlaceOrder_ExpiredKeyIsReplacedByANewOrder()
    {
        GivenAnOrderCanBePlaced();
        var first = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice, "key-1");
        (await _dbContext.IdempotencyKeys.SingleAsync()).CreatedAt = DateTime.UtcNow.AddHours(-25);
        await _dbContext.SaveChangesAsync();

        var second = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 3, "US"), Alice, "key-1");

        Assert.NotEqual(first.OrderNumber, second.OrderNumber);
        var stored = await _dbContext.IdempotencyKeys.SingleAsync();
        Assert.Contains(second.OrderNumber, stored.ResponseBody);
    }

    [Fact]
    public async Task PlaceOrder_FailedRequestLeavesTheKeyFree()
    {
        GivenNormalTime();
        GivenNoPromotion();
        GivenNoDiscount();
        GivenTaxRate("US", 0.10m);
        _erpMock.Setup(e => e.GetProductDetailsAsync("UNKNOWN")).ReturnsAsync((ErpProductDetailsResponse?)null);

        await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("UNKNOWN", 1, "US"), Alice, "key-1"));

        Assert.Equal(0, await _dbContext.IdempotencyKeys.CountAsync());
    }

    [Fact]
    public async Task PlaceOrder_KeyLongerThan255CharactersIsRejected()
    {
        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 1, "US"), Alice, new string('k', 256)));

        Assert.Equal("Idempotency-Key", ex.FieldName);
        Assert.Equal("Idempotency-Key must be at most 255 characters", ex.Message);
    }

    [Fact]
    public async Task BrowseOrderHistory_DefaultsToTheFirstPageOf50()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        var response = await _service.BrowseOrderHistoryAsync(null, Alice);

        Assert.Equal(1, response.Page);
        Assert.Equal(50, response.Size);
        Assert.Equal(1, response.TotalElements);
        Assert.Equal(1, response.TotalPages);
    }

    [Fact]
    public async Task BrowseOrderHistory_PagesNewestFirst()
    {
        for (var i = 1; i <= 5; i++)
        {
            await SeedOrderAt($"ORD-{i}", NormalTime.AddMinutes(i));
        }

        var page2 = await _service.BrowseOrderHistoryAsync(null, Admin, 2, 2);

        Assert.Equal(["ORD-3", "ORD-2"], page2.Orders.Select(o => o.OrderNumber));
        Assert.Equal(5, page2.TotalElements);
        Assert.Equal(3, page2.TotalPages);
    }

    [Fact]
    public async Task BrowseOrderHistory_PagePastTheLastIsEmpty()
    {
        await SeedOrder("ORD-A", OrderStatus.PLACED, "sub-alice", "alice");

        var response = await _service.BrowseOrderHistoryAsync(null, Alice, int.MaxValue, 100);

        Assert.Empty(response.Orders);
        Assert.Equal(1, response.TotalElements);
    }

    [Theory]
    [InlineData(0, null, "page", "Page must be 1 or greater")]
    [InlineData(null, 0, "size", "Page size must be between 1 and 100")]
    [InlineData(null, 101, "size", "Page size must be between 1 and 100")]
    public async Task BrowseOrderHistory_RejectsAnInvalidPage(int? page, int? size, string field, string message)
    {
        var ex = await Assert.ThrowsAsync<ValidationException>(
            () => _service.BrowseOrderHistoryAsync(null, Alice, page, size));

        Assert.Equal(field, ex.FieldName);
        Assert.Equal(message, ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_WithShippingAddressChargesTaxOfTheAddressCountryAndStoresTheTrimmedAddress()
    {
        GivenAnOrderCanBePlaced();
        GivenTaxRate("DE", 0.19m);
        var request = BuildRequest("BOOK-123", 2, "US");
        request.ShippingAddress = new ShippingAddress
        {
            FirstName = " Ana ",
            LastName = "Novak",
            Street = "Main St 1 ",
            PostalCode = "10115",
            City = "Berlin",
            Country = " DE"
        };

        var response = await _service.PlaceOrderAsync(request, Alice);

        var saved = await _dbContext.Orders.SingleAsync(o => o.OrderNumber == response.OrderNumber);
        Assert.Equal("DE", saved.Country);
        Assert.Equal(0.19m, saved.TaxRate);
        Assert.Equal(3.80m, saved.TaxAmount);
        Assert.Equal(23.80m, saved.TotalPrice);
        Assert.Equal(
            "{\"firstName\":\"Ana\",\"lastName\":\"Novak\",\"street\":\"Main St 1\",\"postalCode\":\"10115\",\"city\":\"Berlin\",\"country\":\"DE\"}",
            saved.ShippingAddress);

        var details = await _service.GetOrderAsync(response.OrderNumber, Alice);
        Assert.NotNull(details.ShippingAddress);
        Assert.Equal("Ana", details.ShippingAddress!.FirstName);
        Assert.Equal("Main St 1", details.ShippingAddress.Street);
        Assert.Equal("DE", details.ShippingAddress.Country);
    }

    [Fact]
    public async Task PlaceOrder_WithShippingAddressToUnknownCountryIsAShippingAddressCountryError()
    {
        GivenAnOrderCanBePlaced();
        _taxMock.Setup(g => g.GetTaxDetailsAsync("XX")).ReturnsAsync((TaxDetailsResponse?)null);
        var request = BuildRequest("BOOK-123", 1, "US");
        request.ShippingAddress = Address("XX");

        var ex = await Assert.ThrowsAsync<ValidationException>(() => _service.PlaceOrderAsync(request, Alice));

        Assert.Equal("shippingAddress.country", ex.FieldName);
        Assert.Equal("Country does not exist: XX", ex.Message);
    }

    [Fact]
    public async Task PlaceOrder_QuickOrderHasNoShippingAddress()
    {
        GivenAnOrderCanBePlaced();

        var response = await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice);

        Assert.Null((await _dbContext.Orders.SingleAsync()).ShippingAddress);
        Assert.Null((await _service.GetOrderAsync(response.OrderNumber, Alice)).ShippingAddress);
    }

    [Fact]
    public async Task PlaceOrder_SameKeyWithADifferentShippingAddressIsRejected()
    {
        GivenAnOrderCanBePlaced();
        GivenTaxRate("DE", 0.19m);
        GivenTaxRate("GB", 0.20m);
        var first = BuildRequest("BOOK-123", 2, "US");
        first.ShippingAddress = Address("DE");
        await _service.PlaceOrderAsync(first, Alice, "key-1");

        var second = BuildRequest("BOOK-123", 2, "US");
        second.ShippingAddress = Address("GB");
        var ex = await Assert.ThrowsAsync<ValidationException>(() => _service.PlaceOrderAsync(second, Alice, "key-1"));

        Assert.Equal("Idempotency-Key has already been used with a different request", ex.Message);
    }

    [Fact]
    public async Task BrowseOrderHistory_AdminCustomerFilterShowsOnlyThatCustomersOrders()
    {
        await SeedOrder("ORD-ALICE", OrderStatus.PLACED, Alice.Subject, Alice.Username);
        await SeedOrder("ORD-BOB", OrderStatus.PLACED, Bob.Subject, Bob.Username);

        var response = await _service.BrowseOrderHistoryAsync(null, Admin, customerFilter: " alice ");

        Assert.Equal(["ORD-ALICE"], response.Orders.Select(o => o.OrderNumber));
        Assert.Equal(1, response.TotalElements);
        Assert.Equal(1, response.TotalPages);
    }

    [Fact]
    public async Task BrowseOrderHistory_BlankCustomerFilterIsNoFilter()
    {
        await SeedOrder("ORD-ALICE", OrderStatus.PLACED, Alice.Subject, Alice.Username);
        await SeedOrder("ORD-BOB", OrderStatus.PLACED, Bob.Subject, Bob.Username);

        var response = await _service.BrowseOrderHistoryAsync(null, Admin, customerFilter: "  ");

        Assert.Equal(2, response.TotalElements);
    }

    [Fact]
    public async Task BrowseOrderHistory_CustomerFilterIsIgnoredForACustomer()
    {
        await SeedOrder("ORD-ALICE", OrderStatus.PLACED, Alice.Subject, Alice.Username);
        await SeedOrder("ORD-BOB", OrderStatus.PLACED, Bob.Subject, Bob.Username);

        var response = await _service.BrowseOrderHistoryAsync(null, Alice, customerFilter: "bob");

        Assert.Equal(["ORD-ALICE"], response.Orders.Select(o => o.OrderNumber));
    }

    private static ShippingAddress Address(string country) => new()
    {
        FirstName = "Ana",
        LastName = "Novak",
        Street = "Main St 1",
        PostalCode = "10115",
        City = "Berlin",
        Country = country
    };

    [Fact]
    public async Task PlaceOrder_TakesTheTotalWithTheGivenTokenAndStoresThePaymentReference()
    {
        GivenAnOrderCanBePlaced();
        _paymentMock.Setup(g => g.PayAsync(22.00m, "tok_visa"))
            .ReturnsAsync(new PaymentPayResponse { Status = PaymentPayResponse.Approved, PaymentReference = "PAY-42" });
        var request = BuildRequest("BOOK-123", 2, "US");
        request.PaymentToken = "tok_visa";

        var response = await _service.PlaceOrderAsync(request, Alice);

        Assert.Equal("PAY-42", (await _service.GetOrderAsync(response.OrderNumber, Alice)).PaymentReference);
    }

    [Fact]
    public async Task PlaceOrder_WithoutATokenPaysWithTheDefaultToken()
    {
        GivenAnOrderCanBePlaced();

        await _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice);

        _paymentMock.Verify(g => g.PayAsync(22.00m, OrderService.DefaultPaymentToken), Times.Once);
    }

    [Fact]
    public async Task PlaceOrder_AFreeOrderTakesNoPayment()
    {
        GivenAnOrderCanBePlaced();
        GivenProductExists("FREE-1", 0.00m);

        var response = await _service.PlaceOrderAsync(BuildRequest("FREE-1", 2, "US"), Alice);

        _paymentMock.Verify(g => g.PayAsync(It.IsAny<decimal>(), It.IsAny<string>()), Times.Never);
        Assert.Null((await _service.GetOrderAsync(response.OrderNumber, Alice)).PaymentReference);
    }

    [Fact]
    public async Task PlaceOrder_ADeclinedPaymentFailsTheOrderAndStoresNothing()
    {
        GivenAnOrderCanBePlaced();
        _paymentMock.Setup(g => g.PayAsync(It.IsAny<decimal>(), "tok_declined"))
            .ReturnsAsync(new PaymentPayResponse { Status = "DECLINED", Reason = "Card declined" });
        var request = BuildRequest("BOOK-123", 2, "US");
        request.PaymentToken = "tok_declined";

        var ex = await Assert.ThrowsAsync<ValidationException>(() => _service.PlaceOrderAsync(request, Alice));

        Assert.Equal("Payment was declined", ex.Message);
        Assert.Null(ex.FieldName);
        Assert.Empty(_dbContext.Orders);
    }

    [Fact]
    public async Task PlaceOrder_AnUnavailableProviderFailsTheOrderAndStoresNothing()
    {
        GivenAnOrderCanBePlaced();
        _paymentMock.Setup(g => g.PayAsync(It.IsAny<decimal>(), It.IsAny<string>()))
            .ThrowsAsync(new PaymentUnavailableException("Payment API returned status 503"));

        await Assert.ThrowsAsync<PaymentUnavailableException>(() => _service.PlaceOrderAsync(BuildRequest("BOOK-123", 2, "US"), Alice));

        Assert.Empty(_dbContext.Orders);
    }

    private void GivenAnOrderCanBePlaced()
    {
        GivenNormalTime();
        GivenProductExists("BOOK-123", 10.00m);
        GivenNoPromotion();
        GivenNoDiscount();
        GivenTaxRate("US", 0.10m);
    }

    private void GivenNormalTime() =>
        _clockMock.Setup(g => g.GetCurrentTimeAsync()).ReturnsAsync(NormalTime);

    private void GivenProductExists(string sku, decimal price) =>
        _erpMock.Setup(g => g.GetProductDetailsAsync(sku))
            .ReturnsAsync(new ErpProductDetailsResponse { Price = price });

    private void GivenNoPromotion() =>
        _erpMock.Setup(g => g.GetPromotionDetailsAsync())
            .ReturnsAsync(new ErpGetPromotionResponse { PromotionActive = false, Discount = 1m });

    private void GivenNoDiscount() =>
        _couponMock.Setup(s => s.GetDiscountAsync(null)).ReturnsAsync(0m);

    private void GivenTaxRate(string country, decimal rate) =>
        _taxMock.Setup(g => g.GetTaxDetailsAsync(country))
            .ReturnsAsync(new TaxDetailsResponse { TaxRate = rate });

    private static PlaceOrderRequest BuildRequest(string sku, int quantity, string country) =>
        new() { Sku = sku, Quantity = quantity, Country = country };

    private async Task SeedOrder(string orderNumber, OrderStatus status, string? owner = null, string? ownerName = null)
    {
        _dbContext.Orders.Add(new Order
        {
            OrderNumber = orderNumber,
            OrderTimestamp = NormalTime,
            Country = "US",
            Sku = "BOOK-123",
            Quantity = 1,
            UnitPrice = 10m,
            BasePrice = 10m,
            DiscountRate = 0m,
            DiscountAmount = 0m,
            SubtotalPrice = 10m,
            TaxRate = 0.10m,
            TaxAmount = 1m,
            TotalPrice = 11m,
            Status = status,
            Owner = owner,
            OwnerName = ownerName
        });
        await _dbContext.SaveChangesAsync();
    }

    private async Task SeedOrderAt(string orderNumber, DateTime orderTimestamp)
    {
        await SeedOrder(orderNumber, OrderStatus.PLACED);
        var order = await _dbContext.Orders.SingleAsync(o => o.OrderNumber == orderNumber);
        order.OrderTimestamp = orderTimestamp;
        await _dbContext.SaveChangesAsync();
    }

    private async Task AssertSavedOrder(PlaceOrderResponse response)
    {
        var saved = await _dbContext.Orders.FirstAsync();
        Assert.StartsWith("ORD-", saved.OrderNumber);
        Assert.Equal(response.OrderNumber, saved.OrderNumber);
        Assert.Equal(NormalTime, saved.OrderTimestamp);
        Assert.Equal("BOOK-123", saved.Sku);
        Assert.Equal(2, saved.Quantity);
        Assert.Equal("US", saved.Country);
        Assert.Equal(10.00m, saved.UnitPrice);
        Assert.Equal(20.00m, saved.BasePrice);
        Assert.Equal(0m, saved.DiscountRate);
        Assert.Equal(0m, saved.DiscountAmount);
        Assert.Equal(20.00m, saved.SubtotalPrice);
        Assert.Equal(0.10m, saved.TaxRate);
        Assert.Equal(2.00m, saved.TaxAmount);
        Assert.Equal(22.00m, saved.TotalPrice);
        Assert.Equal(OrderStatus.PLACED, saved.Status);
        Assert.Null(saved.AppliedCouponCode);
    }
}

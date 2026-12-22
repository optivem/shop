using Common;
using Dsl.Port.Given.Steps;
using Dsl.Core.Scenario.Given;
using Driver.Port;
using Driver.Port.Dtos;
using Common.Domain;
using static Dsl.Core.Scenario.ScenarioDefaults;
using Driver.Port.Shared;

namespace Dsl.Core.Scenario.Given;

public class GivenOrder : BaseGiven, IGivenOrder
{
    private string? _orderNumber;
    private string? _sku;
    private string? _quantity;
    private string? _country;
    private string? _couponCodeAlias;
    private string? _idempotencyKey;
    private OrderStatus _status;
    private readonly GivenStage _given;
    private string? _placedByAlias;
    private string? _placedAt;

    public GivenOrder(GivenStage givenClause) : base(givenClause)
    {
        _given = givenClause;
        WithOrderNumber(DefaultOrderNumber);
        WithSku(DefaultSku);
        WithQuantity(DefaultQuantity);
        WithCountry(DefaultCountry);
        WithCouponCode(Empty);
        WithStatus(DefaultOrderStatus);
    }

    public GivenOrder WithOrderNumber(string orderNumber)
    {
        _orderNumber = orderNumber;
        return this;
    }

    IGivenOrder IGivenOrder.WithOrderNumber(string orderNumber) => WithOrderNumber(orderNumber);

    public GivenOrder WithSku(string? sku)
    {
        _sku = sku;
        return this;
    }

    IGivenOrder IGivenOrder.WithSku(string? sku) => WithSku(sku);

    public GivenOrder WithQuantity(string? quantity)
    {
        _quantity = quantity;
        return this;
    }

    IGivenOrder IGivenOrder.WithQuantity(string? quantity) => WithQuantity(quantity);

    public GivenOrder WithCountry(string? country)
    {
        _country = country;
        return this;
    }

    IGivenOrder IGivenOrder.WithCountry(string? country) => WithCountry(country);

    public GivenOrder WithCouponCode(string? couponCodeAlias)
    {
        _couponCodeAlias = couponCodeAlias;
        return this;
    }

    IGivenOrder IGivenOrder.WithCouponCode(string? couponCode) => WithCouponCode(couponCode);

    public GivenOrder WithIdempotencyKey(string? idempotencyKey)
    {
        _idempotencyKey = idempotencyKey;
        return this;
    }

    IGivenOrder IGivenOrder.WithIdempotencyKey(string? idempotencyKey) => WithIdempotencyKey(idempotencyKey);

    public GivenOrder PlacedAt(string orderTimestamp)
    {
        _placedAt = orderTimestamp;
        return this;
    }

    IGivenOrder IGivenOrder.PlacedAt(string orderTimestamp) => PlacedAt(orderTimestamp);

    public GivenOrder PlacedByCustomer()
    {
        _placedByAlias = null;
        return this;
    }

    public GivenOrder PlacedByCustomer(string alias)
    {
        _given.RegisterCustomer(alias);
        _placedByAlias = alias;
        return this;
    }

    IGivenOrder IGivenOrder.PlacedByCustomer() => PlacedByCustomer();

    IGivenOrder IGivenOrder.PlacedByCustomer(string alias) => PlacedByCustomer(alias);

    internal bool IsPlacedByDefaultCustomer => _placedByAlias == null;

    public GivenOrder WithStatus(OrderStatus status)
    {
        _status = status;
        return this;
    }

    IGivenOrder IGivenOrder.WithStatus(OrderStatus status) => WithStatus(status);

    internal override async Task Execute(UseCaseDsl app)
    {
        if (_placedAt != null)
        {
            (await app.Clock().ReturnsTime()
                .Time(_placedAt)
                .Execute())
                .ShouldSucceed();
        }

        app.ActAs(_placedByAlias == null ? _given.DefaultCustomer() : _given.ResolveCustomer(_placedByAlias));
        try
        {
            await PlaceAndCancel(app);
        }
        finally
        {
            app.ActAs(UserIdentity.Default);
        }

        if (_status == OrderStatus.Shipped)
        {
            (await app.Carrier().ReturnsShipmentCreated()
                .OrderNumber(_orderNumber)
                .TrackingNumber($"{DefaultTrackingNumber}-{_orderNumber}")
                .Execute())
                .ShouldSucceed();

            var shop = await app.MyShop(Channel!);
            (await shop.ShipOrder()
                .OrderNumber(_orderNumber)
                .Execute())
                .ShouldSucceed();
        }

        if (_status == OrderStatus.Delivered)
        {
            var shop = await app.MyShop(Channel!);
            (await shop.DeliverOrder()
                .OrderNumber(_orderNumber)
                .Execute())
                .ShouldSucceed();
        }
    }

    private async Task PlaceAndCancel(UseCaseDsl app)
    {
        var shop = await app.MyShop(Channel!);

        (await shop.PlaceOrder()
            .OrderNumber(_orderNumber)
            .Sku(_sku)
            .Quantity(_quantity)
            .Country(_country)
            .CouponCode(_couponCodeAlias)
            .IdempotencyKey(_idempotencyKey)
            .Execute())
            .ShouldSucceed();

        if (_status == OrderStatus.Cancelled)
        {
            (await shop.CancelOrder()
                .OrderNumber(_orderNumber)
                .Execute())
                .ShouldSucceed();
        }
    }
}

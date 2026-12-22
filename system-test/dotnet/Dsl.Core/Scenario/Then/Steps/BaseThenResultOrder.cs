using System.Runtime.CompilerServices;
using Dsl.Port;
using Dsl.Port.Then.Steps;
using Dsl.Core.Shared;
using Dsl.Core.Scenario;
using Driver.Adapter;
using Driver.Port.Dtos;
using Common.Domain;
using Dsl.Core.UseCase.UseCases;
using Shouldly;

namespace Dsl.Core.Scenario.Then;

public abstract class BaseThenResultOrder<TSuccessResponse, TSuccessVerification, TDerived>
    : IThenOrder
    where TSuccessVerification : ResponseVerification<TSuccessResponse>
    where TDerived : BaseThenResultOrder<TSuccessResponse, TSuccessVerification, TDerived>
{
    protected readonly ThenStage<TSuccessResponse, TSuccessVerification> _thenClause;
    protected readonly Func<Task<string>> _orderNumberFactory;
    protected readonly List<Action<ViewOrderVerification>> _verifications = [];

    // The order details page shows no shipping address, so an order whose shipping address is checked is read through
    // the API even when the scenario runs on the UI channel in dynamic mode.
    private bool _checksShippingAddress;

    private bool _checksTrackingNumber;

    protected BaseThenResultOrder(
        ThenStage<TSuccessResponse, TSuccessVerification> thenClause,
        Func<Task<string>> orderNumberFactory)
    {
        _thenClause = thenClause;
        _orderNumberFactory = orderNumberFactory;
    }

    protected abstract Task<ViewOrderVerification?> RunPrelude(ExecutionResult<TSuccessResponse, TSuccessVerification> result);

    protected TDerived Self => (TDerived)this;

    public TDerived HasStatus(OrderStatus expectedStatus)
    {
        _verifications.Add(v => v.Status(expectedStatus));
        return Self;
    }

    IThenOrder IThenOrder.HasStatus(OrderStatus expectedStatus) => HasStatus(expectedStatus);

    public TDerived HasBasePrice(string basePrice)
    {
        _verifications.Add(v => v.BasePrice(basePrice));
        return Self;
    }

    IThenOrder IThenOrder.HasBasePrice(string basePrice) => HasBasePrice(basePrice);

    public TDerived HasSubtotalPrice(string expectedSubtotalPrice)
    {
        _verifications.Add(v => v.SubtotalPrice(expectedSubtotalPrice));
        return Self;
    }

    IThenOrder IThenOrder.HasSubtotalPrice(string expectedSubtotalPrice) => HasSubtotalPrice(expectedSubtotalPrice);

    public TDerived HasTotalPrice(string expectedTotalPrice)
    {
        _verifications.Add(v => v.TotalPrice(expectedTotalPrice));
        return Self;
    }

    IThenOrder IThenOrder.HasTotalPrice(string expectedTotalPrice) => HasTotalPrice(expectedTotalPrice);

    public TDerived HasTaxRate(string expectedTaxRate)
    {
        _verifications.Add(v => v.TaxRate(expectedTaxRate));
        return Self;
    }

    IThenOrder IThenOrder.HasTaxRate(string expectedTaxRate) => HasTaxRate(expectedTaxRate);

    public TDerived HasTaxAmount(string expectedTaxAmount)
    {
        _verifications.Add(v => v.TaxAmount(expectedTaxAmount));
        return Self;
    }

    IThenOrder IThenOrder.HasTaxAmount(string expectedTaxAmount) => HasTaxAmount(expectedTaxAmount);

    public TDerived HasDiscountRate(string expectedDiscountRate)
    {
        _verifications.Add(v => v.DiscountRate(expectedDiscountRate));
        return Self;
    }

    IThenOrder IThenOrder.HasDiscountRate(string expectedDiscountRate) => HasDiscountRate(expectedDiscountRate);

    public TDerived HasDiscountAmount(string expectedDiscountAmount)
    {
        _verifications.Add(v => v.DiscountAmount(expectedDiscountAmount));
        return Self;
    }

    IThenOrder IThenOrder.HasDiscountAmount(string expectedDiscountAmount) => HasDiscountAmount(expectedDiscountAmount);

    public TDerived HasAppliedCoupon(string expectedCouponCode)
    {
        _verifications.Add(v => v.AppliedCouponCode(expectedCouponCode));
        return Self;
    }

    IThenOrder IThenOrder.HasAppliedCoupon(string expectedCouponCode) => HasAppliedCoupon(expectedCouponCode);

    public TDerived HasAppliedCoupon()
    {
        _verifications.Add(v => v.AppliedCouponCode(ScenarioDefaults.DefaultCouponCode));
        return Self;
    }

    IThenOrder IThenOrder.HasAppliedCoupon() => HasAppliedCoupon();

    public TDerived HasPaymentReference(string expectedPaymentReference)
    {
        _verifications.Add(v => v.PaymentReference(expectedPaymentReference));
        return Self;
    }

    IThenOrder IThenOrder.HasPaymentReference(string expectedPaymentReference) => HasPaymentReference(expectedPaymentReference);

    public TDerived HasTrackingNumberFromCarrier()
    {
        _checksTrackingNumber = true;
        return Self;
    }

    IThenOrder IThenOrder.HasTrackingNumberFromCarrier() => HasTrackingNumberFromCarrier();

    public TDerived HasNoAppliedCoupon()
    {
        _verifications.Add(v => v.NoAppliedCoupon());
        return Self;
    }

    IThenOrder IThenOrder.HasNoAppliedCoupon() => HasNoAppliedCoupon();

    public TDerived OffersCancelOrder()
    {
        _verifications.Add(v => v.CancelOffered(true));
        return Self;
    }

    IThenOrder IThenOrder.OffersCancelOrder() => OffersCancelOrder();

    public TDerived DoesNotOfferCancelOrder()
    {
        _verifications.Add(v => v.CancelOffered(false));
        return Self;
    }

    IThenOrder IThenOrder.DoesNotOfferCancelOrder() => DoesNotOfferCancelOrder();

    public TDerived OffersDeliverOrder()
    {
        _verifications.Add(v => v.DeliverOffered(true));
        return Self;
    }

    IThenOrder IThenOrder.OffersDeliverOrder() => OffersDeliverOrder();

    public TDerived DoesNotOfferDeliverOrder()
    {
        _verifications.Add(v => v.DeliverOffered(false));
        return Self;
    }

    IThenOrder IThenOrder.DoesNotOfferDeliverOrder() => DoesNotOfferDeliverOrder();

    public TDerived OffersShipOrder()
    {
        _verifications.Add(v => v.ShipOffered(true));
        return Self;
    }

    IThenOrder IThenOrder.OffersShipOrder() => OffersShipOrder();

    public TDerived DoesNotOfferShipOrder()
    {
        _verifications.Add(v => v.ShipOffered(false));
        return Self;
    }

    IThenOrder IThenOrder.DoesNotOfferShipOrder() => DoesNotOfferShipOrder();

    public TDerived HasNoTrackingNumber()
    {
        _verifications.Add(v => v.NoTrackingNumber());
        return Self;
    }

    IThenOrder IThenOrder.HasNoTrackingNumber() => HasNoTrackingNumber();

    public TDerived HasOrderNumberPrefix(string expectedPrefix)
    {
        _verifications.Add(v => v.OrderNumberHasPrefix(expectedPrefix));
        return Self;
    }

    IThenOrder IThenOrder.HasOrderNumberPrefix(string expectedPrefix) => HasOrderNumberPrefix(expectedPrefix);

    public TDerived HasOrderNumber(string orderNumber)
    {
        _verifications.Add(v => v.OrderNumber(orderNumber));
        return Self;
    }

    IThenOrder IThenOrder.HasOrderNumber(string orderNumber) => HasOrderNumber(orderNumber);

    public TDerived DoesNotHaveOrderNumber(string orderNumber)
    {
        _verifications.Add(v => v.OrderNumberIsNot(orderNumber));
        return Self;
    }

    IThenOrder IThenOrder.DoesNotHaveOrderNumber(string orderNumber) => DoesNotHaveOrderNumber(orderNumber);

    public TDerived HasSku(string expectedSku)
    {
        _verifications.Add(v => v.Sku(expectedSku));
        return Self;
    }

    IThenOrder IThenOrder.HasSku(string expectedSku) => HasSku(expectedSku);

    public TDerived HasQuantity(int expectedQuantity)
    {
        _verifications.Add(v => v.Quantity(expectedQuantity));
        return Self;
    }

    IThenOrder IThenOrder.HasQuantity(int expectedQuantity) => HasQuantity(expectedQuantity);

    public TDerived HasCountry(string expectedCountry)
    {
        _verifications.Add(v => v.Country(expectedCountry));
        return Self;
    }

    IThenOrder IThenOrder.HasCountry(string expectedCountry) => HasCountry(expectedCountry);

    public TDerived HasUnitPrice(string expectedUnitPrice)
    {
        _verifications.Add(v => v.UnitPrice(expectedUnitPrice));
        return Self;
    }

    IThenOrder IThenOrder.HasUnitPrice(string expectedUnitPrice) => HasUnitPrice(expectedUnitPrice);

    public TDerived HasDiscountRateGreaterThanOrEqualToZero()
    {
        _verifications.Add(v => v.DiscountRateGreaterThanOrEqualToZero());
        return Self;
    }

    IThenOrder IThenOrder.HasDiscountRateGreaterThanOrEqualToZero() => HasDiscountRateGreaterThanOrEqualToZero();

    public TDerived HasDiscountAmountGreaterThanOrEqualToZero()
    {
        _verifications.Add(v => v.DiscountAmountGreaterThanOrEqualToZero());
        return Self;
    }

    IThenOrder IThenOrder.HasDiscountAmountGreaterThanOrEqualToZero() => HasDiscountAmountGreaterThanOrEqualToZero();

    public TDerived HasSubtotalPriceGreaterThanZero()
    {
        _verifications.Add(v => v.SubtotalPriceGreaterThanZero());
        return Self;
    }

    IThenOrder IThenOrder.HasSubtotalPriceGreaterThanZero() => HasSubtotalPriceGreaterThanZero();

    public TDerived HasTaxRateGreaterThanOrEqualToZero()
    {
        _verifications.Add(v => v.TaxRateGreaterThanOrEqualToZero());
        return Self;
    }

    IThenOrder IThenOrder.HasTaxRateGreaterThanOrEqualToZero() => HasTaxRateGreaterThanOrEqualToZero();

    public TDerived HasTaxAmountGreaterThanOrEqualToZero()
    {
        _verifications.Add(v => v.TaxAmountGreaterThanOrEqualToZero());
        return Self;
    }

    IThenOrder IThenOrder.HasTaxAmountGreaterThanOrEqualToZero() => HasTaxAmountGreaterThanOrEqualToZero();

    public TDerived HasTotalPriceGreaterThanZero()
    {
        _verifications.Add(v => v.TotalPriceGreaterThanZero());
        return Self;
    }

    IThenOrder IThenOrder.HasTotalPriceGreaterThanZero() => HasTotalPriceGreaterThanZero();

    public TDerived HasShippingAddress(string firstName, string lastName, string street, string postalCode, string city, string country)
    {
        _checksShippingAddress = true;
        _verifications.Add(v => v.ShippingAddress(firstName, lastName, street, postalCode, city, country));
        return Self;
    }

    IThenOrder IThenOrder.HasShippingAddress(string firstName, string lastName, string street, string postalCode, string city, string country)
        => HasShippingAddress(firstName, lastName, street, postalCode, city, country);

    public TDerived HasNoShippingAddress()
    {
        _checksShippingAddress = true;
        _verifications.Add(v => v.NoShippingAddress());
        return Self;
    }

    IThenOrder IThenOrder.HasNoShippingAddress() => HasNoShippingAddress();

    public TDerived HasCountryCode(string expectedCountry)
    {
        _verifications.Add(v => v.CountryCode(expectedCountry));
        return Self;
    }

    IThenOrder IThenOrder.HasCountryCode(string expectedCountry) => HasCountryCode(expectedCountry);

    public TDerived HasShippingAddressWithCountryCode(string firstName, string lastName, string street, string postalCode, string city, string country)
    {
        _checksShippingAddress = true;
        _verifications.Add(v => v.ShippingAddressWithCountryCode(firstName, lastName, street, postalCode, city, country));
        return Self;
    }

    IThenOrder IThenOrder.HasShippingAddressWithCountryCode(string firstName, string lastName, string street, string postalCode, string city, string country)
        => HasShippingAddressWithCountryCode(firstName, lastName, street, postalCode, city, country);

    public TaskAwaiter GetAwaiter() => Execute().GetAwaiter();

    private async Task Execute()
    {
        var result = await _thenClause.GetExecutionResult();
        var cachedVerification = await RunPrelude(result);

        var orderNumber = await _orderNumberFactory();

        ViewOrderVerification verification;
        ViewOrderResponse? order;
        if (cachedVerification != null)
        {
            verification = cachedVerification;
            order = result.Result.SuccessResponse() as ViewOrderResponse;
        }
        else
        {
            var shop = _checksShippingAddress
                ? await _thenClause.App.MyShop(ChannelMode.Static, _thenClause.Channel!)
                : await _thenClause.App.MyShop(_thenClause.Channel!);
            var viewOrderResult = await shop.ViewOrder().OrderNumber(orderNumber).Execute();
            verification = viewOrderResult.ShouldSucceed();
            order = viewOrderResult.SuccessResponse();
        }

        foreach (var v in _verifications)
        {
            v(verification);
        }

        if (_checksTrackingNumber)
        {
            var trackingNumber = order?.TrackingNumber;
            trackingNumber.ShouldNotBeNullOrWhiteSpace("Tracking number");
            var shipment = await _thenClause.App.Carrier().GetShipment().TrackingNumber(trackingNumber).Execute();
            verification.CarrierShipment(shipment.SuccessResponse());
        }
    }
}

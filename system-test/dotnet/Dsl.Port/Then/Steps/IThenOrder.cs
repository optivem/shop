using System.Runtime.CompilerServices;
using Driver.Port.Dtos;
using Common.Domain;

namespace Dsl.Port.Then.Steps;

public interface IThenOrder
{
    IThenOrder HasSku(string expectedSku);

    IThenOrder HasQuantity(int expectedQuantity);

    IThenOrder HasCountry(string expectedCountry);

    IThenOrder HasUnitPrice(string expectedUnitPrice);

    IThenOrder HasBasePrice(string basePrice);

    IThenOrder HasSubtotalPrice(string expectedSubtotalPrice);

    IThenOrder HasTotalPrice(string expectedTotalPrice);

    IThenOrder HasStatus(OrderStatus expectedStatus);

    IThenOrder HasDiscountRateGreaterThanOrEqualToZero();

    IThenOrder HasDiscountRate(string expectedDiscountRate);

    IThenOrder HasDiscountAmount(string expectedDiscountAmount);

    IThenOrder HasAppliedCoupon(string expectedCouponCode);

    IThenOrder HasAppliedCoupon();

    /// <summary>The order keeps the Payment provider's reference for its payment.</summary>
    IThenOrder HasPaymentReference(string expectedPaymentReference);

    /// <summary>The order shows the tracking number the carrier gave its shipment.</summary>
    IThenOrder HasTrackingNumberFromCarrier();

    /// <summary>The order used no coupon: the UI shows "None".</summary>
    IThenOrder HasNoAppliedCoupon();

    /// <summary>The order details offer Cancel Order (UI only).</summary>
    IThenOrder OffersCancelOrder();

    /// <summary>The order details do not offer Cancel Order (UI only).</summary>
    IThenOrder DoesNotOfferCancelOrder();

    /// <summary>The order details offer Deliver Order (UI only).</summary>
    IThenOrder OffersDeliverOrder();

    /// <summary>The order details do not offer Deliver Order (UI only).</summary>
    IThenOrder DoesNotOfferDeliverOrder();

    /// <summary>The order details offer Ship Order (UI only).</summary>
    IThenOrder OffersShipOrder();

    /// <summary>The order details do not offer Ship Order (UI only).</summary>
    IThenOrder DoesNotOfferShipOrder();

    IThenOrder HasNoTrackingNumber();

    IThenOrder HasDiscountAmountGreaterThanOrEqualToZero();

    IThenOrder HasSubtotalPriceGreaterThanZero();

    IThenOrder HasTaxRate(string expectedTaxRate);

    IThenOrder HasTaxRateGreaterThanOrEqualToZero();

    IThenOrder HasTaxAmount(string expectedTaxAmount);

    IThenOrder HasTaxAmountGreaterThanOrEqualToZero();

    IThenOrder HasTotalPriceGreaterThanZero();

    IThenOrder HasOrderNumberPrefix(string expectedPrefix);

    /// <summary>The order is the one known in this scenario by the given order-number alias.</summary>
    IThenOrder HasOrderNumber(string orderNumber);

    /// <summary>The order is not the one known in this scenario by the given order-number alias.</summary>
    IThenOrder DoesNotHaveOrderNumber(string orderNumber);

    /// <summary>The order ships to this address; the country is resolved like <see cref="HasCountry"/>.</summary>
    IThenOrder HasShippingAddress(string firstName, string lastName, string street, string postalCode, string city, string country);

    IThenOrder HasNoShippingAddress();

    /// <summary>The country as a code, such as "DE", not an alias: checkout offers only real shipping countries.</summary>
    IThenOrder HasCountryCode(string expectedCountry);

    /// <summary>The shipping address, with its country as a code, not an alias.</summary>
    IThenOrder HasShippingAddressWithCountryCode(string firstName, string lastName, string street, string postalCode, string city, string country);

    TaskAwaiter GetAwaiter();
}

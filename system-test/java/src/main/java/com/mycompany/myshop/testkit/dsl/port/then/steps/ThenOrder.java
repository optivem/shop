package com.mycompany.myshop.testkit.dsl.port.then.steps;

import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.mycompany.myshop.testkit.dsl.port.then.steps.base.ThenStep;

public interface ThenOrder extends ThenStep<ThenOrder> {
    ThenOrder hasSku(String expectedSku);

    ThenOrder hasQuantity(int expectedQuantity);

    ThenOrder hasCountry(String expectedCountry);

    ThenOrder hasUnitPrice(String expectedUnitPrice);

    ThenOrder hasBasePrice(String expectedBasePrice);

    ThenOrder hasSubtotalPrice(String expectedSubtotalPrice);

    ThenOrder hasTotalPrice(String expectedTotalPrice);

    ThenOrder hasStatus(OrderStatus expectedStatus);

    ThenOrder hasTotalPriceGreaterThanZero();

    ThenOrder hasOrderNumberPrefix(String expectedPrefix);

    /** The order is the one known in this scenario by the given order-number alias. */
    ThenOrder hasOrderNumber(String orderNumber);

    /** The order is not the one known in this scenario by the given order-number alias. */
    ThenOrder doesNotHaveOrderNumber(String orderNumber);

    ThenOrder hasDiscountRate(String expectedDiscountRate);

    ThenOrder hasDiscountAmount(String expectedDiscountAmount);

    ThenOrder hasAppliedCouponCode(String expectedCouponCode);

    ThenOrder hasAppliedCoupon(String expectedCouponCode);

    ThenOrder hasAppliedCoupon();

    /** The order keeps the Payment provider's reference for its payment. */
    ThenOrder hasPaymentReference(String expectedPaymentReference);

    /** The order shows the tracking number the carrier gave its shipment. */
    ThenOrder hasTrackingNumberFromCarrier();

    /** The order used no coupon: the UI shows "None". */
    ThenOrder hasNoAppliedCoupon();

    /** The order details offer Cancel Order (UI only). */
    ThenOrder offersCancelOrder();

    /** The order details do not offer Cancel Order (UI only). */
    ThenOrder doesNotOfferCancelOrder();

    /** The order details offer Deliver Order (UI only). */
    ThenOrder offersDeliverOrder();

    /** The order details do not offer Deliver Order (UI only). */
    ThenOrder doesNotOfferDeliverOrder();

    /** The order details offer Ship Order (UI only). */
    ThenOrder offersShipOrder();

    /** The order details do not offer Ship Order (UI only). */
    ThenOrder doesNotOfferShipOrder();

    ThenOrder hasNoTrackingNumber();

    ThenOrder hasTaxRate(String expectedTaxRate);

    ThenOrder hasTaxAmount(String expectedTaxAmount);

    /** The country is resolved like {@link #hasCountry(String)}. */
    ThenOrder hasShippingAddress(String firstName, String lastName, String street, String postalCode,
                                 String city, String country);

    ThenOrder hasNoShippingAddress();

    /** The country as a code, such as "DE", not an alias: checkout offers only real shipping countries. */
    ThenOrder hasCountryCode(String expectedCountry);

    /** The shipping address, with its country as a code, not an alias. */
    ThenOrder hasShippingAddressWithCountryCode(String firstName, String lastName, String street, String postalCode,
                                                String city, String country);
}

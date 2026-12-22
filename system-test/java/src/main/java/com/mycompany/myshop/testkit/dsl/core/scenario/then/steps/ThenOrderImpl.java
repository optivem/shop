package com.mycompany.myshop.testkit.dsl.core.scenario.then.steps;

import com.mycompany.myshop.testkit.dsl.core.shared.ResponseVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultContext;
import com.mycompany.myshop.testkit.dsl.port.then.steps.ThenOrder;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.mycompany.myshop.testkit.dsl.core.usecase.usecases.PlaceOrderVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.usecases.ViewOrderVerification;

public class ThenOrderImpl<R, V extends ResponseVerification<R>>
        extends BaseThenStep<R, V> implements ThenOrder {
    private final ViewOrderVerification orderVerification;

    public ThenOrderImpl(UseCaseDsl app, ExecutionResultContext executionResult, String orderNumber, V successVerification) {
        super(app, executionResult, successVerification);
        if (orderNumber == null) {
            throw new IllegalStateException("Cannot verify order: no order number available from the executed operation");
        }
        if (successVerification instanceof ViewOrderVerification viewOrderVerification) {
            this.orderVerification = viewOrderVerification;
        } else {
            this.orderVerification = app.myShop().viewOrder()
                    .orderNumber(orderNumber)
                    .execute()
                    .shouldSucceed();
        }
    }

    public ThenOrderImpl<R, V> hasSku(String expectedSku) {
        orderVerification.sku(expectedSku);
        return this;
    }

    public ThenOrderImpl<R, V> hasQuantity(int expectedQuantity) {
        orderVerification.quantity(expectedQuantity);
        return this;
    }

    public ThenOrderImpl<R, V> hasCountry(String expectedCountry) {
        orderVerification.country(expectedCountry);
        return this;
    }

    public ThenOrderImpl<R, V> hasUnitPrice(String expectedUnitPrice) {
        orderVerification.unitPrice(expectedUnitPrice);
        return this;
    }

    public ThenOrderImpl<R, V> hasStatus(OrderStatus expectedStatus) {
        orderVerification.status(expectedStatus);
        return this;
    }

    public ThenOrderImpl<R, V> hasTotalPrice(String expectedTotalPrice) {
        orderVerification.totalPrice(expectedTotalPrice);
        return this;
    }

    public ThenOrderImpl<R, V> hasTotalPriceGreaterThanZero() {
        orderVerification.totalPriceGreaterThanZero();
        return this;
    }

    public ThenOrderImpl<R, V> hasOrderNumberPrefix(String expectedPrefix) {
        switch (successVerification) {
            case PlaceOrderVerification placeOrderVerification -> placeOrderVerification.orderNumberStartsWith(expectedPrefix);
            case ViewOrderVerification viewOrderVerification -> viewOrderVerification.orderNumberHasPrefix(expectedPrefix);
            case null -> { /* no-op: orderNumber prefix not applicable */ }
            default -> { /* no-op: verification type has no order number prefix check */ }
        }
        orderVerification.orderNumberHasPrefix(expectedPrefix);
        return this;
    }

    public ThenOrderImpl<R, V> hasOrderNumber(String orderNumber) {
        orderVerification.orderNumber(orderNumber);
        return this;
    }

    public ThenOrderImpl<R, V> doesNotHaveOrderNumber(String orderNumber) {
        orderVerification.orderNumberIsNot(orderNumber);
        return this;
    }

    public ThenOrderImpl<R, V> hasBasePrice(String basePrice) {
        orderVerification.basePrice(basePrice);
        return this;
    }

    public ThenOrderImpl<R, V> hasSubtotalPrice(String expectedSubtotalPrice) {
        orderVerification.subtotalPrice(expectedSubtotalPrice);
        return this;
    }

    public ThenOrderImpl<R, V> hasDiscountAmount(String expectedDiscountAmount) {
        orderVerification.discountAmount(expectedDiscountAmount);
        return this;
    }

    public ThenOrderImpl<R, V> hasAppliedCoupon(String expectedCouponCode) {
        orderVerification.appliedCouponCode(expectedCouponCode);
        return this;
    }

    public ThenOrderImpl<R, V> hasAppliedCoupon() {
        return hasAppliedCoupon(executionResult.getCouponCode());
    }

    @Override
    public ThenOrderImpl<R, V> hasPaymentReference(String expectedPaymentReference) {
        orderVerification.paymentReference(expectedPaymentReference);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> hasTrackingNumberFromCarrier() {
        orderVerification.trackingNumberOfCarrierShipment(trackingNumber -> app.carrier().getShipment()
                .trackingNumber(trackingNumber)
                .execute()
                .successResponse());
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> hasNoAppliedCoupon() {
        orderVerification.noAppliedCoupon();
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> offersCancelOrder() {
        orderVerification.cancelOffered(true);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> doesNotOfferCancelOrder() {
        orderVerification.cancelOffered(false);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> offersDeliverOrder() {
        orderVerification.deliverOffered(true);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> doesNotOfferDeliverOrder() {
        orderVerification.deliverOffered(false);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> offersShipOrder() {
        orderVerification.shipOffered(true);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> doesNotOfferShipOrder() {
        orderVerification.shipOffered(false);
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> hasNoTrackingNumber() {
        orderVerification.noTrackingNumber();
        return this;
    }

    public ThenOrderImpl<R, V> hasTaxRate(String expectedTaxRate) {
        orderVerification.taxRate(expectedTaxRate);
        return this;
    }

    public ThenOrderImpl<R, V> hasTaxAmount(String expectedTaxAmount) {
        orderVerification.taxAmount(expectedTaxAmount);
        return this;
    }

    public ThenOrderImpl<R, V> hasDiscountRate(String expectedDiscountRate) {
        orderVerification.discountRate(expectedDiscountRate);
        return this;
    }

    public ThenOrderImpl<R, V> hasAppliedCouponCode(String expectedCouponCode) {
        return hasAppliedCoupon(expectedCouponCode);
    }

    public ThenOrderImpl<R, V> hasShippingAddress(String firstName, String lastName, String street, String postalCode,
                                                  String city, String country) {
        orderVerification.shippingAddress(firstName, lastName, street, postalCode, city, country);
        return this;
    }

    public ThenOrderImpl<R, V> hasCountryCode(String expectedCountry) {
        orderVerification.countryCode(expectedCountry);
        return this;
    }

    public ThenOrderImpl<R, V> hasShippingAddressWithCountryCode(String firstName, String lastName, String street,
                                                                 String postalCode, String city, String country) {
        orderVerification.shippingAddressWithCountryCode(firstName, lastName, street, postalCode, city, country);
        return this;
    }

    public ThenOrderImpl<R, V> hasNoShippingAddress() {
        orderVerification.noShippingAddress();
        return this;
    }

    @Override
    public ThenOrderImpl<R, V> and() {
        return this;
    }
}

package com.mycompany.myshop.testkit.dsl.core.scenario.then.steps;

import com.mycompany.myshop.testkit.dsl.core.shared.ResponseVerification;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultContext;
import com.mycompany.myshop.testkit.dsl.port.ChannelMode;

public abstract class BaseThenStep<R, V extends ResponseVerification<R>> {
    protected final UseCaseDsl app;
    protected final ExecutionResultContext executionResult;
    protected final V successVerification;

    protected BaseThenStep(UseCaseDsl app, ExecutionResultContext executionResult, V successVerification) {
        this.app = app;
        this.executionResult = executionResult;
        this.successVerification = successVerification;
    }

    public BaseThenStep<R, V> and() {
        return this;
    }

    /** Runs axe on the page the When step left open, on the same channel (FT Step 4). */
    protected void expectPageIsAccessible() {
        app.myShop(ChannelMode.DYNAMIC).checkAccessibility().execute().shouldSucceed().noViolations();
    }

    public ThenOrderImpl<R, V> order(String orderNumber) {
        return new ThenOrderImpl<>(app, executionResult, orderNumber, successVerification);
    }

    public ThenOrderImpl<R, V> order() {
        if (executionResult.getOrderNumber() == null) {
            throw new IllegalStateException("Cannot verify order: no order number available from the executed operation");
        }
        return order(executionResult.getOrderNumber());
    }

    public ThenOrderHistoryImpl<R, V> orderHistory() {
        return new ThenOrderHistoryImpl<>(app, executionResult, successVerification);
    }

    public ThenCatalogImpl<R, V> catalog() {
        return new ThenCatalogImpl<>(app, executionResult, successVerification);
    }

    public ThenProductPageImpl<R, V> productPage() {
        return new ThenProductPageImpl<>(app, executionResult, successVerification);
    }

    public ThenCartImpl<R, V> cart() {
        return new ThenCartImpl<>(app, executionResult, successVerification);
    }

    public ThenCheckoutImpl<R, V> checkout() {
        return new ThenCheckoutImpl<>(app, executionResult, successVerification);
    }

    public ThenOrderImpl<R, V> orderFor(String skuAlias) {
        return order(ThenCheckoutImpl.orderNumberFor(app, executionResult, successVerification, skuAlias));
    }

    public ThenProfileImpl<R, V> profile() {
        return new ThenProfileImpl<>(app, executionResult, successVerification, true);
    }

    public ThenClockImpl clock() {
        var verification = app.clock().getTime().execute().shouldSucceed();
        return new ThenClockImpl(app, executionResult, verification);
    }

    public ThenProductImpl product(String skuAlias) {
        var result = app.erp().getProduct().sku(skuAlias).execute();
        return new ThenProductImpl(app, executionResult, result.successResponse(), result.shouldSucceed());
    }

    public ThenCountryImpl country(String countryAlias) {
        var verification = app.tax().getTaxRate().country(countryAlias).execute().shouldSucceed();
        return new ThenCountryImpl(app, executionResult, verification);
    }

    public ThenOrderPlacedEventImpl orderPlacedEvent() {
        return new ThenOrderPlacedEventImpl(app, executionResult);
    }

    public ThenCouponImpl<R, V> coupon(String couponCode) {
        return new ThenCouponImpl<>(app, executionResult, couponCode, successVerification);
    }

    public ThenCouponListImpl<R, V> couponList() {
        return new ThenCouponListImpl<>(app, executionResult, successVerification);
    }

    public ThenCustomerListImpl<R, V> customerList() {
        return new ThenCustomerListImpl<>(app, executionResult, successVerification);
    }

    public ThenCouponImpl<R, V> coupon() {
        return coupon(executionResult.getCouponCode());
    }

}

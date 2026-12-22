package com.mycompany.myshop.testkit.driver.adapter.ui.client.pages;

import com.mycompany.myshop.testkit.common.Converter;
import com.mycompany.myshop.testkit.common.Result;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.mycompany.myshop.testkit.driver.adapter.shared.client.playwright.PageClient;
import com.mycompany.myshop.testkit.driver.port.dtos.error.SystemError;

import java.math.BigDecimal;
import java.time.Instant;

import static com.mycompany.myshop.testkit.dsl.core.usecase.commons.SystemResults.failure;
import static com.mycompany.myshop.testkit.dsl.core.usecase.commons.SystemResults.success;

public class OrderDetailsPage extends BasePage {
    private static final String ORDER_NUMBER_OUTPUT_SELECTOR = "[aria-label='Display Order Number']";
    /** Shown once the order has loaded. */
    public static final String READY_SELECTOR = ORDER_NUMBER_OUTPUT_SELECTOR;
    private static final String ORDER_TIMESTAMP_OUTPUT_SELECTOR = "[aria-label='Display Order Timestamp']";
    private static final String SKU_OUTPUT_SELECTOR = "[aria-label='Display SKU']";
    private static final String COUNTRY_OUTPUT_SELECTOR = "[aria-label='Display Country']";
    private static final String QUANTITY_OUTPUT_SELECTOR = "[aria-label='Display Quantity']";
    private static final String UNIT_PRICE_OUTPUT_SELECTOR = "[aria-label='Display Unit Price']";
    private static final String BASE_PRICE_OUTPUT_SELECTOR = "[aria-label='Display Base Price']";
    private static final String SUBTOTAL_PRICE_OUTPUT_SELECTOR = "[aria-label='Display Subtotal Price']";
    private static final String DISCOUNT_RATE_OUTPUT_SELECTOR = "[aria-label='Display Discount Rate']";
    private static final String DISCOUNT_AMOUNT_OUTPUT_SELECTOR = "[aria-label='Display Discount Amount']";
    private static final String TAX_RATE_OUTPUT_SELECTOR = "[aria-label='Display Tax Rate']";
    private static final String TAX_AMOUNT_OUTPUT_SELECTOR = "[aria-label='Display Tax Amount']";
    private static final String TOTAL_PRICE_OUTPUT_SELECTOR = "[aria-label='Display Total Price']";
    private static final String STATUS_OUTPUT_SELECTOR = "[aria-label='Display Status']";
    private static final String APPLIED_COUPON_OUTPUT_SELECTOR = "[aria-label='Display Applied Coupon']";
    private static final String TRACKING_NUMBER_OUTPUT_SELECTOR = "[aria-label='Display Tracking Number']";
    private static final String CANCEL_ORDER_SELECTOR = "[aria-label='Cancel Order']";
    private static final String SHIP_ORDER_SELECTOR = "[aria-label='Ship Order']";
    private static final String DELIVER_ORDER_SELECTOR = "[aria-label='Deliver Order']";
    private static final String ORDER_LOADED_SELECTOR = ORDER_NUMBER_OUTPUT_SELECTOR + ":visible";
    private static final String ORDER_NOT_FOUND_SELECTOR = "p:has-text('Order not found'):visible";
    private static final String ORDER_ERROR_SELECTOR = ".alert-danger:visible, .notification.error:visible";
    private static final String ORDER_ERROR_PREFIX = "Error:";
    private static final String TEXT_NONE = "None";
    private static final String DOLLAR_SYMBOL = "$";
    private static final String PERCENT_SYMBOL = "%";

    public OrderDetailsPage(PageClient pageClient) {
        super(pageClient);
    }

    /** Waits for the page to show the order, or what it shows instead when the order can't be viewed. */
    public Result<Void, SystemError> getLoadResult(String orderNumber) {
        pageClient.waitForVisible(String.join(", ", ORDER_LOADED_SELECTOR, ORDER_NOT_FOUND_SELECTOR, ORDER_ERROR_SELECTOR));

        if (!pageClient.isHidden(ORDER_LOADED_SELECTOR)) {
            return success();
        }

        if (!pageClient.isHidden(ORDER_NOT_FOUND_SELECTOR)) {
            return failure("Order " + orderNumber + " does not exist.");
        }

        return failure(pageClient.readTextContent(ORDER_ERROR_SELECTOR).replace(ORDER_ERROR_PREFIX, "").trim());
    }

    public String getOrderNumber() {
        return pageClient.readTextContent(ORDER_NUMBER_OUTPUT_SELECTOR);
    }

    public Instant getOrderTimestamp() {
        var textContent = pageClient.readTextContent(ORDER_TIMESTAMP_OUTPUT_SELECTOR);
        return Converter.toInstant(textContent);
    }

    public String getSku() {
        return pageClient.readTextContent(SKU_OUTPUT_SELECTOR);
    }

    public String getCountry() {
        return pageClient.readTextContent(COUNTRY_OUTPUT_SELECTOR);
    }

    public int getQuantity() {
        var textContent = pageClient.readTextContent(QUANTITY_OUTPUT_SELECTOR);
        return Integer.parseInt(textContent);
    }

    public BigDecimal getUnitPrice() {
        return readTextMoney(UNIT_PRICE_OUTPUT_SELECTOR);
    }

    public BigDecimal getBasePrice() {
        return readTextMoney(BASE_PRICE_OUTPUT_SELECTOR);
    }

    public BigDecimal getDiscountRate() {
        return readTextPercentage(DISCOUNT_RATE_OUTPUT_SELECTOR);
    }

    public BigDecimal getDiscountAmount() {
        return readTextMoney(DISCOUNT_AMOUNT_OUTPUT_SELECTOR);
    }

    public BigDecimal getSubtotalPrice() {
        return readTextMoney(SUBTOTAL_PRICE_OUTPUT_SELECTOR);
    }

    public BigDecimal getTaxRate() {
        return readTextPercentage(TAX_RATE_OUTPUT_SELECTOR);
    }

    public BigDecimal getTaxAmount() {
        return readTextMoney(TAX_AMOUNT_OUTPUT_SELECTOR);
    }

    public BigDecimal getTotalPrice() {
        return readTextMoney(TOTAL_PRICE_OUTPUT_SELECTOR);
    }

    public OrderStatus getStatus() {
        var status = pageClient.readTextContent(STATUS_OUTPUT_SELECTOR);
        return OrderStatus.valueOf(status);
    }

    public String getAppliedCoupon() {
        var coupon = pageClient.readTextContent(APPLIED_COUPON_OUTPUT_SELECTOR);
        return TEXT_NONE.equals(coupon) ? null : coupon;
    }

    /** Null while the page shows no tracking number: the order has not been shipped. */
    public String getTrackingNumber() {
        return pageClient.isShownNow(TRACKING_NUMBER_OUTPUT_SELECTOR)
                ? pageClient.readTextContent(TRACKING_NUMBER_OUTPUT_SELECTOR)
                : null;
    }

    public void clickCancelOrder() {
        pageClient.click(CANCEL_ORDER_SELECTOR);
    }

    public void clickShipOrder() {
        pageClient.click(SHIP_ORDER_SELECTOR);
    }

    public void clickDeliverOrder() {
        pageClient.click(DELIVER_ORDER_SELECTOR);
    }

    public boolean isShipButtonHidden() {
        return pageClient.isHidden(SHIP_ORDER_SELECTOR);
    }

    public boolean isDeliverButtonHidden() {
        return pageClient.isHidden(DELIVER_ORDER_SELECTOR);
    }

    public boolean isCancelButtonHidden() {
        return pageClient.isHidden(CANCEL_ORDER_SELECTOR);
    }

    private BigDecimal readTextMoney(String selector) {
        var textContent = pageClient.readTextContent(selector);
        var cleaned = textContent.replace(DOLLAR_SYMBOL, "").trim();
        return new BigDecimal(cleaned);
    }

    private BigDecimal readTextPercentage(String selector) {
        var textContent = pageClient.readTextContent(selector);
        var cleaned = textContent.replace(PERCENT_SYMBOL, "").trim();
        var value = new BigDecimal(cleaned);
        return value.divide(BigDecimal.valueOf(100));
    }
}

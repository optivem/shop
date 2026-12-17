package com.mycompany.myshop.systemtest.latest.acceptance;

import com.mycompany.myshop.systemtest.latest.acceptance.base.BaseAcceptanceTest;
import com.mycompany.myshop.testkit.channel.ChannelType;
import com.mycompany.myshop.testkit.common.domain.OrderStatus;
import com.optivem.testing.Channel;
import com.optivem.testing.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestTemplate;

import static com.mycompany.myshop.testkit.dsl.core.scenario.ScenarioDefaults.DEFAULT_ORDER_NUMBER;
import org.junit.jupiter.api.Disabled;

class PlaceOrderPositiveTest extends BaseAcceptanceTest {
    @Tag("UC-001.1")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldBeAbleToPlaceOrderForValidInput() {
        scenario
                .given().product()
                    .withSku("BOOK-123")
                    .withUnitPrice("20.00")
                .and().country()
                    .withCode("US")
                    .withTaxRate("0.10")
                .when().placeOrder()
                    .withSku("BOOK-123")
                    .withQuantity("5")
                    .withCountry("US")
                .then().shouldSucceed();
    }

    // Placing an order publishes an OrderPlaced event (docs/events/order-placed.md), read from the order-placed topic.
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void placingAnOrderShouldPublishAnOrderPlacedEvent() {
        scenario
                .when().placeOrder()
                .then().shouldSucceed()
                    .and().orderPlacedEvent()
                        .isPublished();
    }

    // Stock: an order for exactly the available quantity is placed.
    @Tag("UC-001.19")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldPlaceAnOrderWithinTheStock() {
        scenario
                .given().product()
                    .withSku("DELL-XPS")
                    .withAvailableQuantity(2)
                .when().placeOrder()
                    .withSku("DELL-XPS")
                    .withQuantity("2")
                .then().shouldSucceed();
    }

    @Tag("UC-001.1")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void orderStatusShouldBePlacedAfterPlacingOrder() {
        scenario
                .when().placeOrder()
                .then().shouldSucceed()
                .and().order()
                    .hasStatus(OrderStatus.PLACED);
    }

    @Tag("UC-001.2")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldCalculateBasePriceAsProductOfUnitPriceAndQuantity() {
        scenario
                .given().product()
                    .withUnitPrice("20.00")
                .when().placeOrder()
                    .withQuantity("5")
                .then().shouldSucceed()
                .and().order()
                    .hasBasePrice("100.00");
    }

    @Tag("UC-001.2")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @DataSource({"20.00", "5", "100.00"})
    @DataSource({"10.00", "3", "30.00"})
    @DataSource({"15.50", "4", "62.00"})
    @DataSource({"99.99", "1", "99.99"})
    void shouldPlaceOrderWithCorrectBasePriceParameterized(String unitPrice, String quantity, String basePrice) {
        scenario
                .given().product()
                    .withUnitPrice(unitPrice)
                .when().placeOrder()
                    .withQuantity(quantity)
                .then().shouldSucceed()
                .and().order()
                    .hasBasePrice(basePrice);
    }

    @Tag("UC-001.1")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void orderPrefixShouldBeORD() {
        scenario
                .when().placeOrder()
                .then().shouldSucceed()
                .and().order()
                    .hasOrderNumberPrefix("ORD-");
    }

    @Tag("UC-001.3")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void discountRateShouldBeAppliedForCoupon() {
        scenario
                .given().coupon()
                    .withCouponCode("SUMMER2025")
                    .withDiscountRate("0.15")
                .when().placeOrder()
                    .withCouponCode("SUMMER2025")
                .then().shouldSucceed()
                .and().order()
                    .hasAppliedCoupon("SUMMER2025")
                    .hasDiscountRate("0.15");
    }

    @Tag("UC-001.3")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void discountRateShouldBeNotAppliedWhenThereIsNoCoupon() {
        scenario
                .when().placeOrder()
                    .withCouponCode(null)
                .then().shouldSucceed()
                .and().order()
                    .hasAppliedCoupon(null)
                    .hasDiscountRate("0.00")
                    .hasDiscountAmount("0.00");
    }

    @Tag("UC-001.3")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void subtotalPriceShouldBeCalculatedAsTheBasePriceMinusDiscountAmountWhenWeHaveCoupon() {
        scenario
                .given().coupon()
                    .withDiscountRate("0.15")
                .and().product()
                    .withUnitPrice("20.00")
                .when().placeOrder()
                    .withCouponCode()
                    .withQuantity("5")
                .then().shouldSucceed()
                .and().order()
                    .hasAppliedCoupon()
                    .hasDiscountRate("0.15")
                    .hasBasePrice("100.00")
                    .hasDiscountAmount("15.00")
                    .hasSubtotalPrice("85.00");
    }

    @Tag("UC-001.3")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void subtotalPriceShouldBeSameAsBasePriceWhenNoCoupon() {
        scenario
                .given().product()
                    .withUnitPrice("20.00")
                .when().placeOrder()
                    .withQuantity("5")
                .then().shouldSucceed()
                .and().order()
                    .hasBasePrice("100.00")
                    .hasDiscountAmount("0.00")
                    .hasSubtotalPrice("100.00");
    }

    @Tag("UC-001.16")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @DataSource({"UK", "0.09"})
    @DataSource({"US", "0.20"})
    void correctTaxRateShouldBeUsedBasedOnCountry(String country, String taxRate) {
        scenario
                .given().country()
                    .withCode(country)
                    .withTaxRate(taxRate)
                .when().placeOrder()
                    .withCountry(country)
                .then().shouldSucceed()
                .and().order()
                    .hasTaxRate(taxRate);
    }

    @Tag("UC-001.16")
    @TestTemplate
    @Channel(value = {ChannelType.API}, alsoForFirstRow = ChannelType.UI)
    @DataSource({"UK", "0.09", "50.00", "4.50", "54.50"})
    @DataSource({"US", "0.20", "100.00", "20.00", "120.00"})
    void totalPriceShouldBeSubtotalPricePlusTaxAmount(String country, String taxRate, String subtotalPrice, String expectedTaxAmount, String expectedTotalPrice) {
        scenario
                .given().country()
                    .withCode(country)
                    .withTaxRate(taxRate)
                .and().product()
                    .withUnitPrice(subtotalPrice)
                .when().placeOrder()
                    .withCountry(country)
                    .withQuantity("1")
                .then().shouldSucceed()
                .and().order()
                    .hasTaxRate(taxRate)
                    .hasSubtotalPrice(subtotalPrice)
                    .hasTaxAmount(expectedTaxAmount)
                    .hasTotalPrice(expectedTotalPrice);
    }

    @Tag("UC-001.16")
    @TestTemplate
    @Channel(ChannelType.API)
    void orderTotalShouldIncludeTax() {
        scenario
                .given().country()
                    .withCode("DE")
                    .withTaxRate("0.19")
                .when().placeOrder()
                    .withCountry("DE")
                .then().shouldSucceed()
                .and().order()
                    .hasSubtotalPrice("20.00")
                    .hasTaxRate("0.19")
                    .hasTotalPrice("23.80");
    }

    @Tag("UC-001.3")
    @TestTemplate
    @Channel(ChannelType.API)
    void orderTotalShouldReflectCouponDiscount() {
        scenario
                .given().coupon()
                    .withCouponCode("DISC10")
                    .withDiscountRate("0.10")
                .when().placeOrder()
                    .withCouponCode("DISC10")
                .then().shouldSucceed()
                .and().order()
                    .hasSubtotalPrice("18.00")
                    .hasDiscountRate("0.10")
                    .hasAppliedCoupon("DISC10")
                    .hasTotalPrice("19.26");
    }

    @Tag("UC-001.3")
    @Tag("UC-001.16")
    @TestTemplate
    @Channel(ChannelType.API)
    void orderTotalShouldApplyCouponDiscountAndTax() {
        scenario
                .given().coupon()
                    .withCouponCode("COMBO10")
                    .withDiscountRate("0.10")
                .and().country()
                    .withCode("GB")
                    .withTaxRate("0.20")
                .when().placeOrder()
                    .withCountry("GB")
                    .withCouponCode("COMBO10")
                .then().shouldSucceed()
                .and().order()
                    .hasSubtotalPrice("18.00")
                    .hasDiscountRate("0.10")
                    .hasTaxRate("0.20")
                    .hasAppliedCoupon("COMBO10")
                    .hasTotalPrice("21.60");
    }

    // Each amount is computed exactly and rounded once, half up, when stored: the total is rounded from the exact
    // subtotal plus tax (8.7125 + 1.7425 = 10.455 -> 10.46), not added up from the rounded 8.71 and 1.74.
    @Tag("UC-001.17")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldRoundEachAmountOnceHalfUp() {
        scenario
                .given().product()
                    .withUnitPrice("10.25")
                .and().coupon()
                    .withCouponCode("ROUND15")
                    .withDiscountRate("0.15")
                .and().country()
                    .withCode("GB")
                    .withTaxRate("0.20")
                .when().placeOrder()
                    .withQuantity("1")
                    .withCountry("GB")
                    .withCouponCode("ROUND15")
                .then().shouldSucceed()
                .and().order()
                    .hasBasePrice("10.25")
                    .hasDiscountAmount("1.54")
                    .hasSubtotalPrice("8.71")
                    .hasTaxAmount("1.74")
                    .hasTotalPrice("10.46");
    }

    @Tag("UC-001.11")
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    void shouldPlaceOrderWithCouponOneUseUnderItsUsageLimit() {
        scenario
                .given().coupon()
                    .withCouponCode("LIMITED2025")
                    .withUsageLimit("2")
                .and().order()
                    .withOrderNumber("ORD-1")
                    .withCouponCode("LIMITED2025")
                .when().placeOrder()
                    .withOrderNumber("ORD-2")
                    .withCouponCode("LIMITED2025")
                .then().shouldSucceed()
                .and().order()
                    .hasAppliedCoupon("LIMITED2025");
    }

    @TestTemplate
    @Channel(ChannelType.API)
    void replayingAnOrderWithTheSameIdempotencyKeyShouldReturnTheOriginalOrder() {
        scenario
                .given().order()
                    .withIdempotencyKey("ORDER-KEY")
                .and().loggedInAsCustomer()
                .when().placeOrder()
                    .withOrderNumber("REPLAYED-ORDER")
                    .withIdempotencyKey("ORDER-KEY")
                .then().shouldSucceed()
                .and().order()
                    .hasOrderNumber(DEFAULT_ORDER_NUMBER);
    }

    @TestTemplate
    @Channel(ChannelType.API)
    void placingTheSameOrderTwiceWithoutAnIdempotencyKeyShouldCreateTwoOrders() {
        scenario
                .given().order()
                .and().loggedInAsCustomer()
                .when().placeOrder()
                    .withOrderNumber("SECOND-ORDER")
                .then().shouldSucceed()
                .and().order()
                    .doesNotHaveOrderNumber(DEFAULT_ORDER_NUMBER);
    }

    @Tag("UC-001.4")
    @TestTemplate
    @Channel(ChannelType.API)
    @DataSource({"US", "0.00", "100.00", "0.00", "100.00"})
    @DataSource({"DE", "0.19", "50.00", "9.50", "59.50"})
    @DataSource({"GB", "0.20", "100.00", "20.00", "120.00"})
    void shouldApplyTaxRateOfShippingAddressCountry(String country, String taxRate, String unitPrice, String taxAmount, String total) {
        scenario
                .given().country()
                    .withCode(country)
                    .withTaxRate(taxRate)
                .and().product()
                    .withUnitPrice(unitPrice)
                .when().placeOrder()
                    .withQuantity("1")
                    .withShippingCountry(country)
                .then().shouldSucceed()
                .and().order()
                    .hasTaxRate(taxRate)
                    .hasTaxAmount(taxAmount)
                    .hasTotalPrice(total)
                    .hasCountry(country);
    }

    @Tag("UC-001.15")
    @TestTemplate
    @Channel(ChannelType.API)
    void shouldStoreShippingAddressWithOrder() {
        scenario
                .given().country()
                    .withCode("DE")
                .when().placeOrder()
                    .withShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE")
                .then().shouldSucceed()
                .and().order()
                    .hasShippingAddress("Ana", "Novak", "Main St 1", "10115", "Berlin", "DE")
                    .hasCountry("DE");
    }

    @Tag("UC-001.16")
    @TestTemplate
    @Channel(ChannelType.API)
    void quickOrderShouldHaveNoShippingAddress() {
        scenario
                .when().placeOrder()
                .then().shouldSucceed()
                .and().order()
                    .hasNoShippingAddress();
    }

    // Rule: Shipping fee is $0.10 per kg per unit
    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    @Disabled("#72")
    void shippingFeePerKgShouldBeDerivedFromProductWeight() {
        scenario
                .given().product()
                    .withSku("DELL-XPS")
                    .withUnitPrice("100.00")
                    .withWeight("2.0")
                .and().country()
                    .withCode("Taxfreeland")
                    .withTaxRate("0.00")
                .when().placeOrder()
                    .withSku("DELL-XPS")
                    .withQuantity("3")
                    .withCountry("Taxfreeland")
                .then().shouldSucceed()
                .and().order()
                    .hasSubtotalPrice("300.00")
                    .hasShippingFee("0.60")
                    .hasTotalPrice("300.60");
    }

    @TestTemplate
    @Channel({ChannelType.UI, ChannelType.API})
    @Disabled("#72")
    void shippingFeePerKgShouldBeLowerForLighterProduct() {
        scenario
                .given().product()
                    .withSku("HP15")
                    .withUnitPrice("50.00")
                    .withWeight("0.5")
                .and().country()
                    .withCode("Taxfreeland")
                    .withTaxRate("0.00")
                .when().placeOrder()
                    .withSku("HP15")
                    .withQuantity("2")
                    .withCountry("Taxfreeland")
                .then().shouldSucceed()
                .and().order()
                    .hasSubtotalPrice("100.00")
                    .hasShippingFee("0.10")
                    .hasTotalPrice("100.10");
    }
}

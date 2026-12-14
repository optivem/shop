import { test, forChannels, ChannelType } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { DEFAULTS } from '../../../src/testkit/dsl/core/scenario/defaults.js';
import { criteria } from '../../commons/criteria.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    test('shouldBeAbleToPlaceOrderForValidInput', criteria('UC-001.1'), async ({ scenario }) => {
        await scenario
            .given()
            .product()
            .withSku('BOOK-123')
            .withUnitPrice('20.00')
            .and()
            .country()
            .withCode('US')
            .withTaxRate('0.10')
            .when()
            .placeOrder()
            .withSku('BOOK-123')
            .withQuantity("5")
            .withCountry('US')
            .then()
            .shouldSucceed();
    });

    // Stock: an order for exactly the available quantity is placed.
    test('shouldPlaceAnOrderWithinTheStock', criteria('UC-001.19'), async ({ scenario }) => {
        await scenario
            .given()
            .product()
            .withSku('DELL-XPS')
            .withAvailableQuantity(2)
            .when()
            .placeOrder()
            .withSku('DELL-XPS')
            .withQuantity('2')
            .then()
            .shouldSucceed();
    });

    test('orderPrefixShouldBeORD', criteria('UC-001.1'), async ({ scenario }) => {
        await scenario
            .when()
            .placeOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasOrderNumberPrefix('ORD-');
    });

    test('orderStatusShouldBePlacedAfterPlacingOrder', criteria('UC-001.1'), async ({ scenario }) => {
        await scenario
            .when()
            .placeOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasStatus(OrderStatus.PLACED);
    });

    test('shouldCalculateBasePriceAsProductOfUnitPriceAndQuantity', criteria('UC-001.2'), async ({ scenario }) => {
        await scenario
            .given()
            .product()
            .withUnitPrice('20.00')
            .when()
            .placeOrder()
            .withQuantity("5")
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasBasePrice('100.00');
    });

    const basePriceCases = [
        { unitPrice: '20.00', quantity: '5', basePrice: '100.00' },
        { unitPrice: '10.00', quantity: '3', basePrice: '30.00' },
        { unitPrice: '15.50', quantity: '4', basePrice: '62.00' },
        { unitPrice: '99.99', quantity: '1', basePrice: '99.99' },
    ];

    test.eachAlsoFirstRow(basePriceCases)(
        'shouldPlaceOrderWithCorrectBasePriceParameterized_unitPrice=$unitPrice_quantity=$quantity',
        criteria('UC-001.2'),
        async ({ scenario, unitPrice, quantity, basePrice }) => {
            await scenario
                .given()
                .product()
                .withUnitPrice(unitPrice)
                .when()
                .placeOrder()
                .withQuantity(quantity)
                .then()
                .shouldSucceed()
                .and()
                .order()
                .hasBasePrice(basePrice);
        },
    );

    test('discountRateShouldBeAppliedForCoupon', criteria('UC-001.3'), async ({ scenario }) => {
        const code = 'SUMMER2025';
        await scenario
            .given()
            .coupon()
            .withCouponCode(code)
            .withDiscountRate('0.15')
            .when()
            .placeOrder()
            .withCouponCode(code)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasAppliedCoupon(code)
            .hasDiscountRate('0.15');
    });

    test('discountRateShouldBeNotAppliedWhenThereIsNoCoupon', criteria('UC-001.3'), async ({ scenario }) => {
        await scenario
            .when()
            .placeOrder()
            .withCouponCode(null)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasAppliedCoupon(null)
            .hasDiscountRate('0.00')
            .hasDiscountAmount('0.00');
    });

    test('subtotalPriceShouldBeCalculatedAsTheBasePriceMinusDiscountAmountWhenWeHaveCoupon', criteria('UC-001.3'), async ({ scenario }) => {
        await scenario
            .given()
            .coupon()
            .withDiscountRate('0.15')
            .and()
            .product()
            .withUnitPrice('20.00')
            .when()
            .placeOrder()
            .withCouponCode()
            .withQuantity("5")
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasAppliedCoupon()
            .hasDiscountRate('0.15')
            .hasBasePrice('100.00')
            .hasDiscountAmount('15.00')
            .hasSubtotalPrice('85.00');
    });

    test('subtotalPriceShouldBeSameAsBasePriceWhenNoCoupon', criteria('UC-001.3'), async ({ scenario }) => {
        await scenario
            .given()
            .product()
            .withUnitPrice('20.00')
            .when()
            .placeOrder()
            .withQuantity("5")
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasBasePrice('100.00')
            .hasDiscountAmount('0.00')
            .hasSubtotalPrice('100.00');
    });

    const taxRateCases = [
        { country: 'UK', taxRate: '0.09' },
        { country: 'US', taxRate: '0.20' },
    ];

    test.eachAlsoFirstRow(taxRateCases)(
        'correctTaxRateShouldBeUsedBasedOnCountry_country=$country',
        criteria('UC-001.16'),
        async ({ scenario, country, taxRate }) => {
            await scenario
                .given()
                .country()
                .withCode(country)
                .withTaxRate(taxRate)
                .when()
                .placeOrder()
                .withCountry(country)
                .then()
                .shouldSucceed()
                .and()
                .order()
                .hasTaxRate(taxRate);
        },
    );

    const totalPriceCases = [
        { country: 'UK', taxRate: '0.09', subtotalPrice: '50.00', expectedTaxAmount: '4.50', expectedTotalPrice: '54.50' },
        { country: 'US', taxRate: '0.20', subtotalPrice: '100.00', expectedTaxAmount: '20.00', expectedTotalPrice: '120.00' },
    ];

    test.eachAlsoFirstRow(totalPriceCases)(
        'totalPriceShouldBeSubtotalPricePlusTaxAmount_country=$country',
        criteria('UC-001.16'),
        async ({ scenario, country, taxRate, subtotalPrice, expectedTaxAmount, expectedTotalPrice }) => {
            await scenario
                .given()
                .country()
                .withCode(country)
                .withTaxRate(taxRate)
                .and()
                .product()
                .withUnitPrice(subtotalPrice)
                .when()
                .placeOrder()
                .withCountry(country)
                .withQuantity("1")
                .then()
                .shouldSucceed()
                .and()
                .order()
                .hasTaxRate(taxRate)
                .hasSubtotalPrice(subtotalPrice)
                .hasTaxAmount(expectedTaxAmount)
                .hasTotalPrice(expectedTotalPrice);
        },
    );

    // Each amount is computed exactly and rounded once, half up, when stored: the total is rounded from the exact
    // subtotal plus tax (8.7125 + 1.7425 = 10.455 -> 10.46), not added up from the rounded 8.71 and 1.74.
    test('shouldRoundEachAmountOnceHalfUp', criteria('UC-001.17'), async ({ scenario }) => {
        const couponCode = 'ROUND15';
        await scenario
            .given()
            .product()
            .withUnitPrice('10.25')
            .and()
            .coupon()
            .withCouponCode(couponCode)
            .withDiscountRate('0.15')
            .and()
            .country()
            .withCode('GB')
            .withTaxRate('0.20')
            .when()
            .placeOrder()
            .withQuantity("1")
            .withCountry('GB')
            .withCouponCode(couponCode)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasBasePrice('10.25')
            .hasDiscountAmount('1.54')
            .hasSubtotalPrice('8.71')
            .hasTaxAmount('1.74')
            .hasTotalPrice('10.46');
    });

    test('shouldPlaceOrderWithCouponOneUseUnderItsUsageLimit', criteria('UC-001.11'), async ({ scenario }) => {
        const couponCode = 'LIMITED2025';
        await scenario
            .given()
            .coupon()
            .withCouponCode(couponCode)
            .withUsageLimit("2")
            .and()
            .order()
            .withOrderNumber('ORD-1')
            .withCouponCode(couponCode)
            .when()
            .placeOrder()
            .withOrderNumber('ORD-2')
            .withCouponCode(couponCode)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasAppliedCoupon(couponCode);
    });
});

forChannels(ChannelType.API)(() => {
    test('orderTotalShouldIncludeTax', criteria('UC-001.16'), async ({ scenario }) => {
        await scenario
            .given()
            .country()
            .withCode('DE')
            .withTaxRate('0.19')
            .when()
            .placeOrder()
            .withCountry('DE')
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasSubtotalPrice('20.00')
            .hasTaxRate('0.19')
            .hasTotalPrice('23.80');
    });

    test('orderTotalShouldReflectCouponDiscount', criteria('UC-001.3'), async ({ scenario }) => {
        const couponCode = 'DISC10';
        await scenario
            .given()
            .coupon()
            .withCouponCode(couponCode)
            .withDiscountRate('0.10')
            .when()
            .placeOrder()
            .withCouponCode(couponCode)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasSubtotalPrice('18.00')
            .hasDiscountRate('0.10')
            .hasAppliedCoupon(couponCode)
            .hasTotalPrice('19.26');
    });

    test('orderTotalShouldApplyCouponDiscountAndTax', criteria('UC-001.3', 'UC-001.16'), async ({ scenario }) => {
        const comboCode = 'COMBO10';
        await scenario
            .given()
            .coupon()
            .withCouponCode(comboCode)
            .withDiscountRate('0.10')
            .and()
            .country()
            .withCode('GB')
            .withTaxRate('0.20')
            .when()
            .placeOrder()
            .withCountry('GB')
            .withCouponCode(comboCode)
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasSubtotalPrice('18.00')
            .hasDiscountRate('0.10')
            .hasTaxRate('0.20')
            .hasAppliedCoupon(comboCode)
            .hasTotalPrice('21.60');
    });
});

forChannels(ChannelType.API)(() => {
    test('replayingAnOrderWithTheSameIdempotencyKeyShouldReturnTheOriginalOrder', async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .withIdempotencyKey('ORDER-KEY')
            .and()
            .loggedInAsCustomer()
            .when()
            .placeOrder()
            .withOrderNumber('REPLAYED-ORDER')
            .withIdempotencyKey('ORDER-KEY')
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasOrderNumber(DEFAULTS.ORDER_NUMBER);
    });

    test('placingTheSameOrderTwiceWithoutAnIdempotencyKeyShouldCreateTwoOrders', async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .and()
            .loggedInAsCustomer()
            .when()
            .placeOrder()
            .withOrderNumber('SECOND-ORDER')
            .then()
            .shouldSucceed()
            .and()
            .order()
            .doesNotHaveOrderNumber(DEFAULTS.ORDER_NUMBER);
    });
});

forChannels(ChannelType.API)(() => {
    const shippingTaxCases = [
        { country: 'US', taxRate: '0.00', unitPrice: '100.00', taxAmount: '0.00', total: '100.00' },
        { country: 'DE', taxRate: '0.19', unitPrice: '50.00', taxAmount: '9.50', total: '59.50' },
        { country: 'GB', taxRate: '0.20', unitPrice: '100.00', taxAmount: '20.00', total: '120.00' },
    ];

    test.each(shippingTaxCases)(
        'shouldApplyTaxRateOfShippingAddressCountry_country=$country',
        criteria('UC-001.4'),
        async ({ scenario, country, taxRate, unitPrice, taxAmount, total }) => {
            await scenario
                .given()
                .country()
                .withCode(country)
                .withTaxRate(taxRate)
                .and()
                .product()
                .withUnitPrice(unitPrice)
                .when()
                .placeOrder()
                .withQuantity("1")
                .withShippingCountry(country)
                .then()
                .shouldSucceed()
                .and()
                .order()
                .hasTaxRate(taxRate)
                .hasTaxAmount(taxAmount)
                .hasTotalPrice(total)
                .hasCountry(country);
        },
    );

    test('shouldStoreShippingAddressWithOrder', criteria('UC-001.15'), async ({ scenario }) => {
        await scenario
            .given()
            .country()
            .withCode('DE')
            .withTaxRate('0.19')
            .when()
            .placeOrder()
            .withShippingAddress('Ana', 'Novak', 'Main St 1', '10115', 'Berlin', 'DE')
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasShippingAddress('Ana', 'Novak', 'Main St 1', '10115', 'Berlin', 'DE')
            .hasCountry('DE');
    });

    test('quickOrderShouldHaveNoShippingAddress', criteria('UC-001.16'), async ({ scenario }) => {
        await scenario
            .when()
            .placeOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasNoShippingAddress();
    });
});

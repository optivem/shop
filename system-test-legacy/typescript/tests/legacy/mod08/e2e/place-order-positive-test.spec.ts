import { test, forChannels, ChannelType } from './base/BaseE2eTest.js';
import { OrderStatus } from '../../../../src/testkit/common/domain/OrderStatus.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    test('shouldPlaceOrderForValidInput', async ({ scenario }) => {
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
            .hasOrderNumberPrefix('ORD-')
            .hasQuantity(5)
            .hasUnitPrice('20.00')
            .hasStatus(OrderStatus.PLACED)
            .hasTotalPriceGreaterThanZero();
    });
});

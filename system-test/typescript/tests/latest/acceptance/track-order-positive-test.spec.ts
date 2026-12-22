import { test, forChannels, ChannelType } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    test('shouldBeDeliveredWhenTheCarrierReportsDelivery', criteria('UC-015.3'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .withStatus(OrderStatus.SHIPPED)
            .and()
            .loggedInAsCustomer()
            .when()
            .carrierReportsDelivery()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasStatus(OrderStatus.DELIVERED)
            .hasTrackingNumberFromCarrier();
    });
});

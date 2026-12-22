import { test, forChannels, ChannelType } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    test('shouldBeShippedWithTheCarriersTrackingNumber', criteria('UC-012.1'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .and()
            .loggedInAsAdmin()
            .when()
            .shipOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasStatus(OrderStatus.SHIPPED)
            .hasTrackingNumberFromCarrier();
    });

    test('adminShouldBeAbleToShipAnotherCustomersOrder', criteria('UC-012.10'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer('B')
            .and()
            .loggedInAsAdmin()
            .when()
            .shipOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasStatus(OrderStatus.SHIPPED)
            .hasTrackingNumberFromCarrier();
    });
});

forChannels(ChannelType.UI)(() => {
    test('shouldOfferToShipAPlacedOrder', criteria('UC-012.9'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .and()
            .loggedInAsAdmin()
            .when()
            .viewOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .offersShipOrder();
    });
});

import { test, forChannels, ChannelType } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

// The carrier side runs for real here: the carrier numbers the shipment itself and is told that it was delivered.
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

    test('shouldShowTheTrackingNumberAndStatusOfAShippedOrder', criteria('UC-002.4', 'UC-002.5'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .withStatus(OrderStatus.SHIPPED)
            .and()
            .loggedInAsCustomer()
            .when()
            .viewOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .hasStatus(OrderStatus.SHIPPED)
            .hasTrackingNumberFromCarrier();
    });
});

// The UI offers no Cancel Order on a shipped order, so only the API can try.
forChannels(ChannelType.API)(() => {
    // No message check: this suite runs on the real clock, and in the December 31 blackout the refusal reads differently.
    test('shouldNotCancelShippedOrder', criteria('UC-003.8'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .withStatus(OrderStatus.SHIPPED)
            .when()
            .cancelOrder()
            .then()
            .shouldFail()
            .and()
            .order()
            .hasStatus(OrderStatus.SHIPPED);
    });
});

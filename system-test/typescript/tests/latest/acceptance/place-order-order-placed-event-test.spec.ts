import { test, forChannels, ChannelType } from './base/fixtures.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    // Placing an order publishes an OrderPlaced event (docs/events/order-placed.md), read from the order-placed topic.
    test('placingAnOrderShouldPublishAnOrderPlacedEvent', async ({ scenario }) => {
        await scenario
            .when()
            .placeOrder()
            .then()
            .shouldSucceed()
            .and()
            .orderPlacedEvent()
            .isPublished();
    });
});

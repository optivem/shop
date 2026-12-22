import { test, forChannels, ChannelType } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

// Takes the shared carrier stub down; parallel runs that ship orders would clash on it.
test.describe('@isolated', () => {
    test.describe.configure({ mode: 'serial' });
    forChannels(ChannelType.UI, ChannelType.API)(() => {
        test('shouldKeepTheOrderPlacedWhenTheCarrierIsUnavailable', criteria('UC-012.11'), async ({ scenario }) => {
            await scenario
                .given()
                .order()
                .placedByCustomer()
                .and()
                .loggedInAsAdmin()
                .when()
                .shipOrder()
                .withCarrierUnavailable()
                .then()
                .shouldFail()
                .errorMessage('Shipping is temporarily unavailable')
                .and()
                .order()
                .hasStatus(OrderStatus.PLACED)
                .hasNoTrackingNumber();
        });
    });
});

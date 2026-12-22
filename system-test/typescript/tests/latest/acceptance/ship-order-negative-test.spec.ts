import { test, forChannels, ChannelType } from './base/fixtures.js';
import { ErrorMessages } from '../../commons/constants/error-messages.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

forChannels(ChannelType.UI, ChannelType.API)(() => {
    test('customerShouldNotBeAbleToShipOrder', criteria('UC-012.10'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .and()
            .loggedInAsCustomer()
            .when()
            .shipOrder()
            .then()
            .shouldFail()
            .errorMessage(ErrorMessages.PERMISSION_DENIED)
            .and()
            .order()
            .hasStatus(OrderStatus.PLACED);
    });
});

forChannels(ChannelType.API)(() => {
    test.each([{ status: OrderStatus.CANCELLED }, { status: OrderStatus.SHIPPED }, { status: OrderStatus.DELIVERED }])(
        'shouldNotShipOrderThatIsNotPlaced_$status',
        criteria('UC-012.9'),
        async ({ scenario, status }) => {
            await scenario
                .given()
                .order()
                .placedByCustomer()
                .withStatus(status)
                .and()
                .loggedInAsAdmin()
                .when()
                .shipOrder()
                .then()
                .shouldFail()
                .errorMessage('Order cannot be shipped in its current status')
                .and()
                .order()
                .hasStatus(status);
        },
    );

    test('shouldNotShipNonExistentOrder', criteria('UC-012.13'), async ({ scenario }) => {
        await scenario
            .given()
            .loggedInAsAdmin()
            .when()
            .shipOrder()
            .withOrderNumber('NON-EXISTENT-ORDER-99999')
            .then()
            .shouldFail()
            .errorMessage('Order NON-EXISTENT-ORDER-99999 does not exist.');
    });
});

forChannels(ChannelType.UI)(() => {
    test.each([{ status: OrderStatus.CANCELLED }, { status: OrderStatus.DELIVERED }])(
        'shouldNotOfferToShipAnOrderThatIsNotPlaced_$status',
        criteria('UC-012.9'),
        async ({ scenario, status }) => {
            await scenario
                .given()
                .order()
                .placedByCustomer()
                .withStatus(status)
                .and()
                .loggedInAsAdmin()
                .when()
                .viewOrder()
                .then()
                .shouldSucceed()
                .and()
                .order()
                .doesNotOfferShipOrder();
        },
    );

    test('customerShouldNotBeOfferedShipOrder', criteria('UC-012.10'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .and()
            .loggedInAsCustomer()
            .when()
            .viewOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .doesNotOfferShipOrder();
    });

    test('shouldOfferNeitherShipNorCancelOnceTheOrderIsShipped', criteria('UC-012.12'), async ({ scenario }) => {
        await scenario
            .given()
            .order()
            .placedByCustomer()
            .withStatus(OrderStatus.SHIPPED)
            .and()
            .loggedInAsAdmin()
            .when()
            .viewOrder()
            .then()
            .shouldSucceed()
            .and()
            .order()
            .doesNotOfferShipOrder()
            .doesNotOfferCancelOrder();
    });
});

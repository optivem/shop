import { test } from './base/fixtures.js';
import { OrderStatus } from '../../../src/testkit/common/domain/OrderStatus.js';
import { criteria } from '../../commons/criteria.js';

const timesInsideBlackout = [
    '2024-12-31T22:00:00Z',
    '2026-12-31T22:00:01Z',
    '2025-12-31T22:15:00Z',
    '2028-12-31T22:29:59Z',
    '2021-12-31T22:30:00Z',
];

const BLACKOUT_ERROR = 'Order cancellation is not allowed on December 31st between 22:00 and 22:30';

test.describe('@isolated', () => {
    test.describe.configure({ mode: 'serial' });
    test.eachAlsoFirstRow(timesInsideBlackout)(
        'cannotCancelAnOrderOn31stDecBetween2200And2230_$time',
        criteria('UC-003.5'),
        async ({ scenario, time }) => {
            await scenario
                .given()
                .clock()
                .withTime(time)
                .and()
                .order()
                .withStatus(OrderStatus.PLACED)
                .when()
                .cancelOrder()
                .then()
                .shouldFail()
                .errorMessage(BLACKOUT_ERROR)
                .and()
                .order()
                .hasStatus(OrderStatus.PLACED);
        },
    );
});

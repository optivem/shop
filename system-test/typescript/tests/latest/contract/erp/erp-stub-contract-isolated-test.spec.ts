import { test } from '../base/fixtures.js';

test.use({ externalSystemMode: 'stub' });

test.describe('@isolated', () => {
    test.describe.configure({ mode: 'serial' });

    test('shouldBeUnavailableWhenConfiguredUnavailable', async ({ scenario }) => {
        await scenario
            .given()
            .products()
            .withProduct('BOOK-123', '12.00')
            .and()
            .erp()
            .unavailable()
            .then()
            .erp()
            .isUnavailable();
    });
});

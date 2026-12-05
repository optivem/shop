import { test } from '../base/fixtures.js';
import { registerTaxContractTests } from './BaseTaxContractTest.js';

test.use({ externalSystemMode: 'stub' });

// The shared test has an empty Given; the stub has no tax rates of its own, so stand in for the real US rate.
test.beforeEach(async ({ scenario }) => {
    await scenario.given().country().withCode('US').withTaxRate('0.09').then();
});

registerTaxContractTests(test);

test('shouldBeAbleToGetConfiguredTaxRate', async ({ scenario }) => {
    await scenario
        .given()
        .country()
        .withCode('LALA')
        .withTaxRate('0.23')
        .then()
        .country('LALA')
        .hasCountry('LALA')
        .hasTaxRate('0.23');
});

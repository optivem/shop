import { test } from '../base/fixtures.js';
import { registerErpContractTests } from './BaseErpContractTest.js';

test.use({ externalSystemMode: 'stub' });

registerErpContractTests(test);

test.describe('@isolated', () => {
  test.describe.configure({ mode: 'serial' });

  // Takes the shared ERP stub down; parallel runs would clash on the ERP.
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

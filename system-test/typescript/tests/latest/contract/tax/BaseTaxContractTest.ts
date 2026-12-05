import type { ContractTest } from '../base/BaseExternalSystemContractTest.js';

export function registerTaxContractTests(test: ContractTest): void {
  test('shouldBeAbleToGetTaxRate', async ({ scenario }) => {
    await scenario.given().then().country('US').hasTaxRateIsPositive();
  });
}

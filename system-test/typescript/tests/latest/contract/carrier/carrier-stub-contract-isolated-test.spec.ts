import { test } from '@playwright/test';
import { registerCarrierContractTests } from './BaseCarrierContractTest.js';

// Isolated: the stub's one create-shipment endpoint answers one tracking number at a time, so no other test may stage it meanwhile.
test.describe('@isolated', () => {
  test.describe.configure({ mode: 'serial' });
  registerCarrierContractTests('stub');
});

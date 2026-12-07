import { test } from '@playwright/test';
import { registerPaymentContractTests } from './BasePaymentContractTest.js';

// Isolated: the stub's one payments endpoint answers one outcome at a time, so no other test may stage it meanwhile.
test.describe('@isolated', () => {
  test.describe.configure({ mode: 'serial' });
  registerPaymentContractTests('stub');
});

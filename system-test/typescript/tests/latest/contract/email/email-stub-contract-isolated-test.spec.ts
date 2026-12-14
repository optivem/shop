import { test } from '@playwright/test';
import { registerEmailContractTests } from './BaseEmailContractTest.js';

// Isolated: the stub's one emails endpoint answers one outcome at a time, so no other test may stage it meanwhile.
test.describe('@isolated', () => {
  test.describe.configure({ mode: 'serial' });
  registerEmailContractTests('stub');
});

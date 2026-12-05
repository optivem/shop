import { test } from '../base/fixtures.js';
import { registerClockContractTests } from './BaseClockContractTest.js';

test.use({ externalSystemMode: 'stub' });

// The shared test has an empty Given; the stub has no time of its own, so stand in for the real clock's.
test.beforeEach(async ({ scenario }) => {
    await scenario.given().clock().then();
});

registerClockContractTests(test);

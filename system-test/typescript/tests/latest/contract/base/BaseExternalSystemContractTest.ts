// Shared contract-test helper module for latest.
//
// Each spec file pins the external-system
// mode with `test.use({ externalSystemMode: 'stub' | 'real' })`, so this module exposes only the test-type alias used by the per-entity
// contract helpers (BaseClockContractTest, BaseErpContractTest, BaseTaxContractTest).

import type { withApp } from '../../../../src/testkit/fixtures/withApp.js';

export type ContractTest = ReturnType<typeof withApp>;

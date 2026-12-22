// Playwright fixture that gives a Carrier contract test its carrier driver, and a second one for a test
// about two scenarios sharing the carrier. The contract tests drive the Carrier directly, for the statuses
// no scenario step reads; the tests stay behind this composition root because tests/latest must not import the driver layer (see eslint.config.mjs, optivem/shop#221).
import { test as base } from '@playwright/test';
import { loadConfiguration } from '../../../config/configuration-loader.js';
import { CarrierRealDriver } from '../driver/adapter/external/carrier/carrier-real-driver.js';
import { CarrierStubDriver } from '../driver/adapter/external/carrier/carrier-stub-driver.js';
import type { CarrierDriver } from '../driver/port/external/carrier/carrier-driver.js';
import type { ExternalSystemMode } from '../dsl/port/external-system-mode.js';

export function withCarrier(externalSystemMode: ExternalSystemMode) {
  async function useCarrier(use: (carrier: CarrierDriver) => Promise<void>) {
    const baseUrl = loadConfiguration({ externalSystemMode }).externalSystems.carrier.url;
    const driver = externalSystemMode === 'stub' ? new CarrierStubDriver(baseUrl) : new CarrierRealDriver(baseUrl);
    try {
      await use(driver);
    } finally {
      await driver.close();
    }
  }

  return base.extend<{ carrier: CarrierDriver; otherCarrier: CarrierDriver }>({
    // eslint-disable-next-line no-empty-pattern
    carrier: async ({}, use) => useCarrier(use),
    // eslint-disable-next-line no-empty-pattern
    otherCarrier: async ({}, use) => useCarrier(use),
  });
}

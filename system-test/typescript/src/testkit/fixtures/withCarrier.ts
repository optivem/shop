// Playwright fixture that gives a Carrier contract test its carrier driver. The Carrier has no
// scenario steps yet, so its contract tests drive it directly; the tests stay behind this composition
// root because tests/latest must not import the driver layer (see eslint.config.mjs, optivem/shop#221).
import { test as base } from '@playwright/test';
import { loadConfiguration } from '../../../config/configuration-loader.js';
import { CarrierRealDriver } from '../driver/adapter/external/carrier/carrier-real-driver.js';
import { CarrierStubDriver } from '../driver/adapter/external/carrier/carrier-stub-driver.js';
import type { CarrierDriver } from '../driver/port/external/carrier/carrier-driver.js';
import type { ExternalSystemMode } from '../dsl/port/external-system-mode.js';

export function withCarrier(externalSystemMode: ExternalSystemMode) {
  return base.extend<{ carrier: CarrierDriver }>({
    // eslint-disable-next-line no-empty-pattern
    carrier: async ({}, use) => {
      const baseUrl = loadConfiguration({ externalSystemMode }).externalSystems.carrier.url;
      const driver = externalSystemMode === 'stub' ? new CarrierStubDriver(baseUrl) : new CarrierRealDriver(baseUrl);
      try {
        await use(driver);
      } finally {
        await driver.close();
      }
    },
  });
}

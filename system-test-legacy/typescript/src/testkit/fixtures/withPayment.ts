// Playwright fixture that gives a Payment contract test its provider driver. The Payment provider has no
// scenario steps yet, so its contract tests drive it directly; the tests stay behind this composition
// root because tests/latest must not import the driver layer (see eslint.config.mjs, optivem/shop#221).
import { test as base } from '@playwright/test';
import { loadConfiguration } from '../../../config/configuration-loader.js';
import { PaymentRealDriver } from '../driver/adapter/external/payment/payment-real-driver.js';
import { PaymentStubDriver } from '../driver/adapter/external/payment/payment-stub-driver.js';
import type { PaymentDriver } from '../driver/port/external/payment/payment-driver.js';
import type { ExternalSystemMode } from '../dsl/port/external-system-mode.js';

export function withPayment(externalSystemMode: ExternalSystemMode) {
  return base.extend<{ payment: PaymentDriver }>({
    // eslint-disable-next-line no-empty-pattern
    payment: async ({}, use) => {
      const baseUrl = loadConfiguration({ externalSystemMode }).externalSystems.payment.url;
      const driver = externalSystemMode === 'stub' ? new PaymentStubDriver(baseUrl) : new PaymentRealDriver(baseUrl);
      try {
        await use(driver);
      } finally {
        await driver.close();
      }
    },
  });
}

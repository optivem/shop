// Playwright fixture that gives an Email contract test its service driver. The Email service has no
// scenario steps yet, so its contract tests drive it directly; the tests stay behind this composition
// root because tests/latest must not import the driver layer (see eslint.config.mjs, optivem/shop#221).
import { test as base } from '@playwright/test';
import { loadConfiguration } from '../../../config/configuration-loader.js';
import { EmailRealDriver } from '../driver/adapter/external/email/email-real-driver.js';
import { EmailStubDriver } from '../driver/adapter/external/email/email-stub-driver.js';
import type { EmailDriver } from '../driver/port/external/email/email-driver.js';
import type { ExternalSystemMode } from '../dsl/port/external-system-mode.js';

// The Email simulator and stub are served next to Payment, so the base URL is Payment's with /email in its
// place, unless EMAIL_API_BASE_URL_<MODE> says otherwise.
function emailBaseUrl(externalSystemMode: ExternalSystemMode): string {
  const fromEnv = process.env[`EMAIL_API_BASE_URL_${externalSystemMode.toUpperCase()}`];
  if (fromEnv) return fromEnv;
  return loadConfiguration({ externalSystemMode }).externalSystems.payment.url.replace('/payment', '/email');
}

export function withEmail(externalSystemMode: ExternalSystemMode) {
  return base.extend<{ email: EmailDriver }>({
    // eslint-disable-next-line no-empty-pattern
    email: async ({}, use) => {
      const baseUrl = emailBaseUrl(externalSystemMode);
      const driver = externalSystemMode === 'stub' ? new EmailStubDriver(baseUrl) : new EmailRealDriver(baseUrl);
      try {
        await use(driver);
      } finally {
        await driver.close();
      }
    },
  });
}

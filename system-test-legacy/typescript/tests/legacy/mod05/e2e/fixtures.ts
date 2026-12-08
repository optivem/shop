import { test as base } from '@playwright/test';
import { chromium } from '@playwright/test';
import type { Browser } from '@playwright/test';
import { loadConfiguration } from '../../../../config/configuration-loader.js';
import { requireExternalSystemMode } from '../../../../src/testkit/dsl/core/env.js';
import type { MyShopDriver } from '../../../../src/testkit/driver/port/my-shop-driver.js';
import type { ErpDriver } from '../../../../src/testkit/driver/port/external/erp/erp-driver.js';
import type { TaxDriver } from '../../../../src/testkit/driver/port/external/tax/tax-driver.js';
import { MyShopApiDriver } from '../../../../src/testkit/driver/adapter/api/my-shop-api-driver.js';
import { MyShopUiDriver } from '../../../../src/testkit/driver/adapter/ui/my-shop-ui-driver.js';
import { ErpRealDriver } from '../../../../src/testkit/driver/adapter/external/erp/erp-real-driver.js';
import { TaxRealDriver } from '../../../../src/testkit/driver/adapter/external/tax/tax-real-driver.js';

// The e2e tests always run against the real test instances: a conflicting EXTERNAL_SYSTEM_MODE fails fast.
requireExternalSystemMode('real', 'the e2e tests');
const config = loadConfiguration({ externalSystemMode: 'real' });

// Driver fixtures for API tests
export const apiTest = base.extend<{ myShopDriver: MyShopDriver; erpDriver: ErpDriver; taxDriver: TaxDriver }>({
    myShopDriver: async ({}, use) => {
        const driver = new MyShopApiDriver(config.myShop.backendApiUrl, config.keycloakUrl);
        await use(driver);
        await driver.close();
    },
    erpDriver: async ({}, use) => {
        const driver = new ErpRealDriver(config.externalSystems.erp.url);
        await use(driver);
        await driver.close();
    },
    taxDriver: async ({}, use) => {
        const driver = new TaxRealDriver(config.externalSystems.tax.url);
        await use(driver);
        await driver.close();
    },
});

// Driver fixtures for UI tests
export const uiTest = base.extend<{ myShopDriver: MyShopDriver; erpDriver: ErpDriver; taxDriver: TaxDriver; _myShopBrowser: Browser }>({
    _myShopBrowser: async ({}, use) => {
        const browser = await chromium.launch();
        await use(browser);
        await browser.close();
    },
    myShopDriver: async ({ _myShopBrowser }, use) => {
        const driver = new MyShopUiDriver(config.myShop.frontendUrl, _myShopBrowser, config.keycloakUrl);
        await use(driver);
        await driver.close();
    },
    erpDriver: async ({}, use) => {
        const driver = new ErpRealDriver(config.externalSystems.erp.url);
        await use(driver);
        await driver.close();
    },
    taxDriver: async ({}, use) => {
        const driver = new TaxRealDriver(config.externalSystems.tax.url);
        await use(driver);
        await driver.close();
    },
});

export { expect } from '@playwright/test';

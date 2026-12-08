import { test as base } from '@playwright/test';
import { chromium } from '@playwright/test';
import type { Browser } from '@playwright/test';
import { loadConfiguration } from '../../../../config/configuration-loader.js';
import { requireExternalSystemMode } from '../../../../src/testkit/dsl/core/env.js';
import { MyShopApiClient } from '../../../../src/testkit/driver/adapter/api/client/MyShopApiClient.js';
import { MyShopUiClient } from '../../../../src/testkit/driver/adapter/ui/client/MyShopUiClient.js';
import { ErpRealClient } from '../../../../src/testkit/driver/adapter/external/erp/client/ErpRealClient.js';

// The e2e tests always run against the real test instances: a conflicting EXTERNAL_SYSTEM_MODE fails fast.
requireExternalSystemMode('real', 'the e2e tests');
const config = loadConfiguration({ externalSystemMode: 'real' });

// Client fixtures for API tests
export const apiTest = base.extend<{ myShopApiClient: MyShopApiClient; erpClient: ErpRealClient }>({
    myShopApiClient: async ({}, use) => {
        await use(new MyShopApiClient(config.myShop.backendApiUrl, config.keycloakUrl));
    },
    erpClient: async ({}, use) => {
        await use(new ErpRealClient(config.externalSystems.erp.url));
    },
});

// Client fixtures for UI tests
export const uiTest = base.extend<{ myShopUiClient: MyShopUiClient; _myShopBrowser: Browser; erpClient: ErpRealClient }>({
    _myShopBrowser: async ({}, use) => {
        const browser = await chromium.launch();
        await use(browser);
        await browser.close();
    },
    myShopUiClient: async ({ _myShopBrowser }, use) => {
        const client = new MyShopUiClient(config.myShop.frontendUrl, _myShopBrowser, config.keycloakUrl);
        await use(client);
        await client.close();
    },
    erpClient: async ({}, use) => {
        await use(new ErpRealClient(config.externalSystems.erp.url));
    },
});

export { expect } from '@playwright/test';
export { config };

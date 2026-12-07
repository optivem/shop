// TypeScript-specific Playwright fixture that provides a `scenario` per test.
// Java/.NET use abstract base test classes for the equivalent setup; TS uses
// `test.extend(...)` composition, so spec fixtures import and invoke this.
//
// The test level decides the external-system mode, as in Java/.NET (`BaseAcceptanceTest` → STUB,
// `BaseE2eTest` → REAL): `withAppAt('acceptance')` always runs in stub mode and `withAppAt('e2e')`
// always in real mode. A conflicting EXTERNAL_SYSTEM_MODE fails fast instead of being ignored.
//
// `withApp()` is for the levels that choose the mode per run or per class: `externalSystemMode` is a
// Playwright option that defaults to EXTERNAL_SYSTEM_MODE (or `defaultExternalSystemMode` when the env
// var is unset), and a spec tied to one mode pins it with `test.use({ externalSystemMode: 'stub' })`.
import { test as base, type Browser } from '@playwright/test';
import { ChannelType } from '../channel/channel-type.js';
import { channelFromEnv, externalSystemModeFromEnv, requireExternalSystemMode } from '../dsl/core/env.js';
import { createScenario, type ExternalSystemMode } from '../test-setup.js';
import type { ScenarioDsl } from '../dsl/scenario-dsl.js';

export interface AppOptions {
    externalSystemMode: ExternalSystemMode;
}

const TEST_LEVEL_MODES = {
    acceptance: 'stub',
    e2e: 'real',
} as const satisfies Record<string, ExternalSystemMode>;

export type FixedModeTestLevel = keyof typeof TEST_LEVEL_MODES;

export function withApp(defaultExternalSystemMode: ExternalSystemMode = 'real') {
    return extendWithScenario(externalSystemModeFromEnv(defaultExternalSystemMode), () => undefined);
}

export function withAppAt(testLevel: FixedModeTestLevel) {
    const fixedMode = TEST_LEVEL_MODES[testLevel];
    requireExternalSystemMode(fixedMode, `the ${testLevel} tests`);
    return extendWithScenario(fixedMode, (mode) => {
        if (mode !== fixedMode) {
            throw new Error(
                `externalSystemMode '${mode}' conflicts with the ${testLevel} tests, which always run in ${fixedMode} mode: remove the test.use override`,
            );
        }
    });
}

function extendWithScenario(defaultMode: ExternalSystemMode, checkMode: (mode: ExternalSystemMode) => void) {
    const channel = channelFromEnv();

    async function useScenario(externalSystemMode: ExternalSystemMode, browser: Browser | undefined, use: (scenario: ScenarioDsl) => Promise<void>) {
        checkMode(externalSystemMode);
        const scenario = createScenario({ channel, externalSystemMode, browser });
        try {
            await use(scenario);
        } finally {
            await scenario.close();
        }
    }

    return base.extend<AppOptions & { scenario: ScenarioDsl }>({
        externalSystemMode: [defaultMode, { option: true }],
        // Only the UI channel depends on Playwright's worker-scoped `browser` fixture,
        // so API runs never launch Chromium.
        scenario:
            channel === ChannelType.UI
                ? async ({ externalSystemMode, browser }, use) => useScenario(externalSystemMode, browser, use)
                : async ({ externalSystemMode }, use) => useScenario(externalSystemMode, undefined, use),
    });
}

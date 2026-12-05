import js from '@eslint/js';
import playwright from 'eslint-plugin-playwright';
import globals from 'globals';
import { defineConfig } from 'eslint/config';
import tseslint from 'typescript-eslint';

// Layer boundaries of the test kit (optivem/shop#221). TypeScript keeps one npm package, so the
// directions the .NET projects get from their references (system-test/dotnet/*/*.csproj) are
// enforced here instead:
//   channel, common       -> nothing else in the kit (Channel.csproj, Common.csproj)
//   driver/port           -> common (Driver.Port)
//   driver/adapter        -> driver/port, common (Driver.Adapter)
//   dsl/port              -> driver/port, common (Dsl.Port)
//   dsl/core              -> dsl/port, driver/adapter, driver/port, channel, common (Dsl.Core)
//   fixtures, test-setup  -> any kit layer: the composition root that wires a scenario per test
//   tests/latest/**       -> anything but the drivers: tests talk to the DSL; only the unit tests
//                            (tests/latest/unit, like the .NET UnitTests) test driver code directly
//   tests/legacy/**       -> any kit layer: the early course modules use clients and drivers directly
// No kit file imports tests/** or config/** (except test-setup, which loads the configuration).
// Each layer name is a unique directory name in the kit, so a relative specifier that passes
// through it targets that layer.
const layer = (name) => ({
    regex: `^\\.\\.?/(?:.*/)?${name}/`,
    message: `Layer boundary: this layer must not import from '${name}/' (see the layer map in eslint.config.mjs, optivem/shop#221).`,
});
const testSetup = {
    regex: '^\\.\\.?/(?:.*/)?test-setup\\.js$',
    message: "Layer boundary: a kit layer must not import 'test-setup', the composition root (see the layer map in eslint.config.mjs, optivem/shop#221).",
};
const outsideKit = [layer('tests'), layer('config'), layer('fixtures'), testSetup];
const restrict = (files, forbidden, ignores = []) => ({
    files,
    ignores,
    rules: { 'no-restricted-imports': ['error', { patterns: forbidden }] },
});

export default defineConfig(
    {
        ignores: ['playwright-report/**', 'test-results/**', 'junit-results/**', 'dist/**'],
    },
    js.configs.recommended,
    ...tseslint.configs.recommendedTypeChecked,
    ...tseslint.configs.stylisticTypeChecked,
    {
        ...playwright.configs['flat/recommended'],
        files: ['tests/**'],
        rules: {
            ...playwright.configs['flat/recommended'].rules,
            'playwright/expect-expect': [
                'warn',
                {
                    assertFunctionNames: ['shouldSucceed', 'shouldFail', 'shouldBeRunning', 'assertThatResult', 'isUnavailable'],
                    assertFunctionPatterns: ['^has[A-Z]', '^contains[A-Z]'],
                },
            ],
            'playwright/no-skipped-test': ['warn', { allowConditional: true }],
        },
    },
    {
        languageOptions: {
            globals: globals.node,
            parserOptions: {
                projectService: true,
                tsconfigRootDir: import.meta.dirname,
            },
        },
        rules: {
            '@typescript-eslint/no-unused-vars': ['error', { argsIgnorePattern: '^_' }],
            '@typescript-eslint/consistent-type-imports': ['error', { fixStyle: 'inline-type-imports' }],
            '@typescript-eslint/no-import-type-side-effects': 'error',
        },
    },
    restrict(['src/testkit/channel/**'], [layer('common'), layer('driver'), layer('dsl'), ...outsideKit]),
    restrict(['src/testkit/common/**'], [layer('channel'), layer('driver'), layer('dsl'), ...outsideKit]),
    restrict(['src/testkit/driver/port/**'], [layer('channel'), layer('adapter'), layer('dsl'), ...outsideKit]),
    restrict(['src/testkit/driver/adapter/**'], [layer('channel'), layer('dsl'), ...outsideKit]),
    restrict(['src/testkit/dsl/port/**'], [layer('channel'), layer('adapter'), layer('core'), ...outsideKit]),
    restrict(['src/testkit/dsl/core/**', 'src/testkit/dsl/*.ts'], outsideKit),
    restrict(['src/testkit/fixtures/**', 'src/testkit/test-setup.ts'], [layer('tests')]),
    restrict(['tests/latest/**'], [layer('driver')], ['tests/latest/unit/**']),
    {
        files: ['**/*.{js,mjs,cjs}'],
        ...tseslint.configs.disableTypeChecked,
    },
);

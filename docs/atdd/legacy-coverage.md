# Covering a legacy app with acceptance tests

`system-test-legacy/` holds the course migration modules (`mod02` to `mod11`). Read in order, they are a worked example of how to cover an existing app that has no automated tests, step by step, without changing the app. Each module keeps the tests of the step before it and changes one thing, so a diff between two neighbouring modules shows exactly that step.

Each module is a suite of the same tests rewritten at a higher level of abstraction: the app behaviour under test stays the same, only the way the tests talk to it changes. The module layout is declared per language in `system-test-legacy/<language>/tests.yaml` (the suite ids `mod02-smoke`, `mod03-e2e`, and so on). The Java sources are under `system-test-legacy/java/src/test/java/com/mycompany/myshop/systemtest/legacy/modNN`; .NET and TypeScript mirror them.

For running the suites see the README in each `system-test-legacy/<language>/` folder. A team that covers its own legacy app deletes the folder once it has read it; `system-test/` runs on its own.

## The steps

| Module | Step it demonstrates | What to take from it |
|---|---|---|
| `mod02` | Pin that the app and its dependencies are reachable (smoke tests) | Raw HTTP and browser calls in the test body (`BaseRawTest`). No design yet: prove the system under test and its external systems (ERP, tax) answer, before pinning any behaviour. |
| `mod03` | Pin the current behaviour end to end (E2E tests) | `PlaceOrder` positive and negative tests, through the API and through the UI, still with raw calls. These are characterization tests: they record what the app does today, right or wrong. |
| `mod04` | Extract clients | The raw calls move into `MyShopApiClient`, `MyShopUiClient`, and clients for the external systems. Tests stop knowing URLs and HTTP details. An authorization test is added. |
| `mod05` | Extract drivers | Tests talk to drivers (ports with adapters) instead of clients, so the test says what the system does, not how the call is made. |
| `mod06` | Run one test over several channels | The API and UI tests merge into one test per behaviour, run through a channel driver for each channel (`BaseChannelDriverTest`). The duplicate API/UI test classes disappear. |
| `mod07` | Add the use-case DSL | Tests call use cases of the app (`BaseUseCaseDslTest`) rather than driver methods. Test code reads as business actions. |
| `mod08` | Add the scenario DSL | Tests become given / when / then scenarios (`BaseScenarioDslTest`): the setup of the data an order needs sits in `given`, the action in `when`, the outcome in `then`. |
| `mod09` | Add a stub for each external system | The ERP, tax and clock external systems get stubs, so a test controls their answers (`ClockSmokeTest`, smoke in both stub and real mode). This is what makes tests repeatable and lets them set dates and prices. |
| `mod10` | Add the acceptance stage | Stub-backed acceptance tests (`BaseAcceptanceTest`), isolated variants for tests that change shared state such as the clock, each run on both channels. This is the suite a pipeline acceptance stage runs on every commit. |
| `mod11` | Add contract tests and keep E2E | Contract tests run the same checks against the stub and the real external system (ERP, tax, clock), so a stub cannot drift from the real thing. The real-mode E2E tests stay as the final end-to-end check. |

## How to apply it to your app

1. Start with `mod02`: add smoke tests for the app and each external system it calls. Run them against a real environment.
2. Write `mod03`-style tests for the behaviours you must not break. Record what the app does today. Do not fix the app yet.
3. Refactor the tests only, one module at a time, in the order above. After each step all tests stay green, so a red test means the refactor broke it, never the app.
4. Add the stubs (`mod09`) before the acceptance tests (`mod10`), and the contract tests (`mod11`) as soon as a stub exists, so the stub is verified against the real system.
5. Add the acceptance suite as a pipeline stage (see [Acceptance stage](../pipeline/acceptance-stage.md)) once the `mod10` shape is in place.

See also [test taxonomy](test-taxonomy.md) for what each suite type (smoke, E2E, acceptance, contract) means.

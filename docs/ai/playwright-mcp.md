# Playwright MCP with Claude Code

This demo shows Claude Code driving a real browser through [Playwright MCP](https://github.com/microsoft/playwright-mcp),
so it can write the shop's end-to-end tests and investigate failing or flaky ones from what it sees in the
browser, not only from the code.

## What it costs

- **Playwright MCP**: free and open source; it runs on your machine and starts its own Chromium.
- **Claude Code**: its usage counts against your own Claude plan, as any other Claude Code session does.
- **The tests it writes**: they run in the shop's normal CI (the TypeScript e2e suites), at no extra cost.

## Setup

The server is configured for Claude Code in the repo's [`.mcp.json`](../../.mcp.json), pinned to one version:

```json
{
  "mcpServers": {
    "playwright": { "type": "stdio", "command": "npx", "args": ["-y", "@playwright/mcp@0.0.86"] }
  }
}
```

1. Install Node.js 22 or later (the same as for `system-test/typescript`).
2. Start Claude Code from the repo root. On first use it asks you to approve the project's MCP servers;
   approve `playwright`. Run `/mcp` to check that it is connected.
3. On native Windows (not WSL), if the server does not start, wrap the command:
   `"command": "cmd", "args": ["/c", "npx", "-y", "@playwright/mcp@0.0.86"]` in your own user or local MCP
   config, not in the shared `.mcp.json`.
4. Start the system the tests run against (see [CONTRIBUTING.md](../../CONTRIBUTING.md#running-system-tests)), e.g.
   for the multitier TypeScript variant:

   ```bash
   export GH_OPTIVEM_CONFIG=gh-optivem-multitier-typescript.yaml
   gh optivem system start
   gh optivem system-test setup
   ```

   The URLs the tests use are in `system-test/typescript/config/` (e.g. `frontendUrl` in
   `test-config-acceptance-real.json`).

## Demo 1: write a new E2E test from an acceptance criterion

The e2e tests live in `system-test/typescript/tests/latest/e2e/` and run against the real external systems
(`withAppAt('e2e')`). They are written in the test kit's DSL (`given()` / `when()` / `then()`), never with raw
selectors: the browser is only for finding out what the test should check.

Prompt Claude Code with an acceptance criterion from `docs/shared/specs/use-cases/`, for example:

> Using the Playwright MCP browser, open the shop at the `frontendUrl` from
> `system-test/typescript/config/test-config-acceptance-real.json`, place an order and open its details page
> (UC-002 View Order). Then write an e2e test under `system-test/typescript/tests/latest/e2e/` that checks the
> customer can view a placed order, for both the UI and API channels, using only the existing DSL in
> `src/testkit/dsl`. Run it with `npx playwright test --project=e2e-test tests/latest/e2e` and fix it until it
> passes.

What to watch: Claude takes accessibility snapshots of the page (`browser_snapshot`), clicks through the flow
(`browser_click`, `browser_type`), then maps what it saw onto the DSL steps that already exist.

Example result: [`view-order-positive-test.spec.ts`](../../system-test/typescript/tests/latest/e2e/view-order-positive-test.spec.ts)
(places an order, views it, checks the order number prefix and the `PLACED` status, on the UI and API channels).
CI runs it in the `e2e-api` and `e2e-ui` suites of [`tests.yaml`](../../system-test/typescript/tests.yaml).

## Demo 2: triage a failing or flaky test

When an e2e or acceptance test fails, give Claude the failure and let it reproduce the flow in the browser:

> The test `<test name>` in `system-test/typescript/tests/latest/<level>/<file>` fails with:
> `<paste the error and the step it failed on>`.
> Reproduce the same steps in the Playwright MCP browser against the running system, compare what the page
> shows with what the test expects, and tell me whether it is a test defect, a product defect or a timing
> problem (flaky). Propose the smallest fix, and do not change the test's assertions to make it pass.

For a flaky test, also give it the trace from the failing CI run: Playwright keeps a trace on the first retry
(`trace: 'on-first-retry'` in `playwright.config.ts`), so download the `playwright-report` artifact and open it
with `npx playwright show-trace <trace.zip>`.

What to watch: Claude checks the page state at the failing step (`browser_snapshot`, `browser_console_messages`,
`browser_network_requests`) instead of guessing from the code. Typical findings: a locator that matches two
elements, an assertion that runs before the page has loaded the data, or a real product defect.

To see what the system did behind the page (database rows, application logs), pair it with the shop's own
[test environment MCP server](test-env-mcp.md).

## Good practice

- Keep the tests in the DSL: the browser session is for exploring, not for copying selectors into a spec.
- Review the test Claude writes like any other change; it must fail when the behaviour is broken.
- The MCP browser is separate from the test run: close it (`browser_close`) before a long test run to save memory.

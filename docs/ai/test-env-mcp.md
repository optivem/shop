# Test environment MCP server

A small MCP server, in this repo, that gives Claude Code direct, **read-only** access to the shop's local Docker
test environment: the database and the application logs. When a test fails, Claude can check what the system
actually did (which rows were written, what the backend logged), not only what the browser showed through
[Playwright MCP](playwright-mcp.md).

It points at the local Docker stacks only. It needs no secrets, no cloud access, and costs nothing to run; Claude
Code's own usage counts against your Claude plan as usual.

## Tools

| Tool | What it does |
|------|--------------|
| `list_containers` | Lists the containers of a local stack: compose service, state, status. |
| `query_test_data` | Runs one read-only SQL statement in the stack's Postgres and returns CSV (up to `maxRows`, default 200). |
| `fetch_logs` | Returns the last `tail` log lines (default 200) of one service, oldest first, optionally only those newer than `since` (`10m`, `2h` or an ISO date) or that contain a text (an order number, `error`). |

Each tool takes `environment`: `real` (the default; compose project `my-shop-real`, real external-system simulators)
or `stub` (`my-shop-stub`, the stubbed external systems the acceptance tests use). Both are the stacks that
`gh optivem system start` starts.

**Read-only, three ways**: the query must be a single read statement (`SELECT`, `WITH`, `EXPLAIN`, `SHOW`, `TABLE`,
`VALUES`; no semicolons, no psql backslash commands); it runs inside `BEGIN TRANSACTION READ ONLY ... ROLLBACK`;
and the session defaults to read-only transactions with a 10 second statement timeout. The server runs `docker`
without a shell, so no argument is interpreted by one.

## Setup

The code is in [`tools/test-env-mcp/`](../../tools/test-env-mcp/) (TypeScript, the official
[MCP TypeScript SDK](https://github.com/modelcontextprotocol/typescript-sdk)). It reads the database through
`docker exec ... psql` and the logs through `docker logs`, so Postgres does not have to be exposed on a host port.

1. Install Node.js 22 or later and Docker.
2. Build it once (again after pulling changes to it):

   ```bash
   cd tools/test-env-mcp
   npm ci
   npm run build     # npm test runs the unit tests
   ```

3. It is registered for Claude Code in the repo's [`.mcp.json`](../../.mcp.json) as `shop-test-env`
   (`node tools/test-env-mcp/dist/index.js`, so start Claude Code from the repo root). Approve it when Claude Code
   asks, and check it with `/mcp`.
4. Start a stack, e.g. `gh optivem system start` (both stacks) or `gh optivem system start --system real` (the real one).

Defaults that match every compose file under `docker/`: database service `postgres`, user and database `app`.
Override them with the `TEST_ENV_DB_SERVICE`, `TEST_ENV_DB_USER` and `TEST_ENV_DB_NAME` environment variables
(`"env"` in the `.mcp.json` entry).

## Demo: diagnose a failing test

With the stack running, both MCP servers connected, and a failing test (for example an acceptance test that
expects an order to be `CANCELLED` but sees `PLACED`), prompt Claude Code:

> The test `<test name>` in `system-test/typescript/tests/latest/<level>/<file>` fails with `<error>`.
> Reproduce the steps in the Playwright MCP browser against the `<real|stub>` stack. Then use the shop-test-env
> tools to check what the system did: find the order in the database (start from the tables in
> `information_schema.tables`) and read the backend's logs for that order number. Tell me whether the test, the
> product or the environment is wrong, with the evidence from the browser, the database and the logs, and propose
> the smallest fix.

What to watch: Claude lists the containers, queries the order row and its status, searches the backend logs
(`fetch_logs` with the order number in `contains`, or `error`), and ties the three views together: what the page
showed, what was stored, and what the backend logged.

## Limits

- Local Docker only: it cannot reach the cloud environments, by design.
- Logs are whatever the containers write to stdout and stderr. For traces and metrics, use the opt-in
  observability stack ([Observability](../observability.md)).
- It shows test data, which is synthetic. Do not point it at a database with real customer data.

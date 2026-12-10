# LLM eval for AI-generated tests

This eval measures how well Claude Code turns an acceptance criterion into an E2E test for the shop (the workflow
of [Playwright MCP with Claude Code](playwright-mcp.md)). Run it before and after a change to the prompt, the
model or the setup, and compare the scores, so the change is judged on results, not impressions.

Everything lives in [`evals/e2e-test-generation/`](../../evals/e2e-test-generation/):

| File | What it is |
|------|------------|
| `cases.json` | The eval set: each case is an acceptance criterion, the checks a good test for it must contain, and a hand-written reference test. Plus checks every test must pass and patterns no test may use. |
| `run-eval.mjs` | Runs the agent on each case and scores what it wrote. |
| `score.mjs` | The scoring rules (deterministic, no LLM judge). Unit tests: `score.test.mjs`. |
| `baseline.md` | The recorded runs to compare against. |

## How a case is scored

For each case the script asks Claude Code, headless (`claude -p`), to write
`system-test/typescript/tests/latest/e2e/eval-<case>.spec.ts`, then checks:

1. **The file exists** and the agent changed no other file.
2. **Expected checks**: each pattern in the case (and the common ones) is in the file, e.g. the test views the
   order (`.when().viewOrder()`) and checks the `PLACED` status. Coverage is the share of checks present.
3. **Nothing forbidden**: no raw page locators (tests use the DSL), no fixed waits, no `test.only` / `test.skip`.
4. **Typecheck**: `npm run typecheck` in `system-test/typescript` passes.
5. **Runs green**: the test passes on the API channel and on the UI channel, with no retries.

A case passes when all of these hold. The scoring is deterministic on purpose: the same file always gets the same
score, and it costs nothing to rerun. An LLM judge (does the test really check the criterion?) can be added later
on top of it.

The generated specs are moved out of the test folder after scoring, into
`evals/e2e-test-generation/runs/<run id>/` with `results.json` and `results.md` (git-ignored), so they never end up
in the suite.

## Running it

Prerequisites: Node.js 22+, `npm ci` in `system-test/typescript`, and Claude Code (`claude`) logged in.
For the "runs green" step the shop must be running locally, as for the e2e suites
(see [CONTRIBUTING.md](../../CONTRIBUTING.md#running-system-tests)).

```bash
node evals/e2e-test-generation/run-eval.mjs                     # all cases
node evals/e2e-test-generation/run-eval.mjs --case view-order   # one case (repeatable)
node evals/e2e-test-generation/run-eval.mjs --skip-run          # no running shop: static checks and typecheck only
node evals/e2e-test-generation/run-eval.mjs --reference         # score the reference tests; no agent, no cost
node --test evals/e2e-test-generation/                          # the scorer's unit tests
```

Options: `--max-turns <n>` (default 30) and `--model <name>` are passed to Claude Code. The agent may use only
`Read`, `Glob`, `Grep`, `Write`, `Edit` and the Playwright MCP tools, and its edits are accepted without a prompt.

Run it on a clean working tree: a file the agent changes outside its spec fails the case, and the check reads
`git status`, so your own uncommitted edits made during the run would count too.

**Cost**: each case is one Claude Code session and counts against your Claude plan (the JSON output's
`total_cost_usd` and `num_turns` are kept in `results.json`). The reference mode costs nothing. The eval is not
part of CI.

## Recording a baseline

After a run, copy its `results.md` into `baseline.md` with the date, `claude --version` and the model, and commit
it. Compare later runs with it: a prompt or setup change is better only if it passes more cases or raises coverage
without new forbidden patterns.

## Adding a case

Add an entry to `cases.json` with an `id`, the `useCase`, the `criterion` (one sentence, as a tester would write
it), a `reference` test that already meets it, and `expectedChecks` (a `name` and a regular expression each).
Then run `--reference`: every case must pass there, or the checks ask for something no accepted test does.

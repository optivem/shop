# Eval baselines

## Agent baseline

Not recorded yet: it needs a live Claude Code session (your plan's usage) and, for the "runs green" column, the
shop running locally. Record it with:

```bash
node evals/e2e-test-generation/run-eval.mjs
```

then replace this section with the run's `results.md` (from `evals/e2e-test-generation/runs/<run id>/`), plus the
date, the Claude Code version (`claude --version`) and the model.

## Reference run (2026-12-10)

The hand-written reference tests named in `cases.json`, scored with
`node evals/e2e-test-generation/run-eval.mjs --reference`. It shows that every case's expected checks can be met by
a test the team accepts, so a lower agent score is the agent's, not the eval's.

- Mode: reference (hand-written tests, static checks only)
- Agent: none
- Cases passed: 4 of 4
- Average check coverage: 100%

| Case | Passed | Checks | Typecheck | Runs green | Missing checks | Forbidden |
|------|--------|--------|-----------|------------|----------------|-----------|
| place-order | yes | 4/4 | not run | not run | - | - |
| view-order | yes | 7/7 | not run | not run | - | - |
| cancel-order | yes | 6/6 | not run | not run | - | - |
| publish-coupon | yes | 6/6 | not run | not run | - | - |

# Pipeline fix follow-ups (2026-12-01)


## TL;DR

**Why:** Two fixes (ERP `imageUrl: null` in monolith-TS, wake-up dialog names in frontend-react) were pushed from another computer without full verification.
**End result:** The meta-prerelease pipeline is confirmed green on the fix, the wake-up dialog is visually checked, and monolith-TS tolerates null on every optional ERP product field.

Hand-off plan: finish verifying two fixes started on another computer. Remove each item once done; delete this file when empty.

## ▶ Next executable step (resume here)

Item 1: check meta-prerelease run `46625015303` (dispatched 2026-12-01 on `5b09a904`, after `b43db783`). `cross-lang / java tests vs monolith typescript` must be green.

## Context

- **ERP `imageUrl: null` fix** (`b43db783`, pushed). `meta-prerelease-stage` had been red since 2026-11-29 on only `cross-lang / java tests vs monolith typescript`, with every product lookup failing as `Product information can't be retrieved right now`. Cause: `92f07ba5` made monolith-TS validate the ERP product with `imageUrl: z.string().optional()`, and the Java test kit's WireMock stub (`JsonWireMockClient`, no `NON_NULL`) sends `"imageUrl": null`. Fix: `.nullish()` in `system/monolith/typescript/src/lib/external.ts`.
- **Wake-up dialog fix** (frontend-react, committed together with this plan). The external systems' names (ERP, Tax, Clock) were invisible while the dialog showed "Waking up…": the status wouldn't shrink and squeezed the name to zero width in the compact row. Now the name keeps its width and the status text is ellipsized (`DemoWakeUp.tsx`, `wake-up.css`). Typecheck and unit tests pass; not checked visually.

## Items

1. **Check the verification run.** `gh run view 46625015303` (meta-prerelease, dispatched on `5b09a904`, which includes `b43db783`). Expect `cross-lang / java tests vs monolith typescript` to be green. If it's still red, confirm the inner run tested `5b09a904` or later (`HEAD is now at` line) before concluding the fix failed; then look at what the stub returns for the failing products.
   - The earlier run `46620634934` never reached cross-lang: its `multitier-backend-java` commit stage failed on a transient Maven Central outage (inner run `46620794645`, green on rerun), so cross-lang was skipped.
   - `meta-release-stage`: latest run is still the 2026-11-25 timeout (fixed in `7aa44f16`); check its next scheduled run.
   - Any other red job is a separate issue: triage per CLAUDE.md "Fixing Failing Workflows".

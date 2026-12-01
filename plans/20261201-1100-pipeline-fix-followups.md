# Pipeline fix follow-ups (2026-12-01)

> 🤖 **Picked up by agent** — `ValentinaLaptop` at `2026-12-01T10:03:55Z`

## TL;DR

**Why:** Two fixes (ERP `imageUrl: null` in monolith-TS, wake-up dialog names in frontend-react) were pushed from another computer without full verification.
**End result:** The meta-prerelease pipeline is confirmed green on the fix, the wake-up dialog is visually checked, and monolith-TS tolerates null on every optional ERP product field.

Hand-off plan: finish verifying two fixes started on another computer. Remove each item once done; delete this file when empty.

## ▶ Next executable step (resume here)

Item 1: once meta-prerelease run `46620634934` completes, confirm `cross-lang / java tests vs monolith typescript` is green. The `multitier-backend-java` commit-stage failure in it was a transient Maven Central outage (inner run `46620794645`, failed jobs rerun).

## Context

- **ERP `imageUrl: null` fix** (`b43db783`, pushed). `meta-prerelease-stage` had been red since 2026-11-29 on only `cross-lang / java tests vs monolith typescript`, with every product lookup failing as `Product information can't be retrieved right now`. Cause: `92f07ba5` made monolith-TS validate the ERP product with `imageUrl: z.string().optional()`, and the Java test kit's WireMock stub (`JsonWireMockClient`, no `NON_NULL`) sends `"imageUrl": null`. Fix: `.nullish()` in `system/monolith/typescript/src/lib/external.ts`.
- **Wake-up dialog fix** (frontend-react, committed together with this plan). The external systems' names (ERP, Tax, Clock) were invisible while the dialog showed "Waking up…": the status wouldn't shrink and squeezed the name to zero width in the compact row. Now the name keeps its width and the status text is ellipsized (`DemoWakeUp.tsx`, `wake-up.css`). Typecheck and unit tests pass; not checked visually.

## Items

1. **Check the verification run.** `gh run view 46620634934` (meta-prerelease, dispatched on `b43db783`). Expect `cross-lang / java tests vs monolith typescript` to be green. If it's still red, confirm the inner run tested `b43db783` or later (`HEAD is now at` line) before concluding the fix failed; then look at what the stub returns for the failing products.
   - Also check the latest `meta-release-stage` run (last failure 2026-11-25 was the 60-minute timeout, fixed in `7aa44f16`).
   - Any other red job is a separate issue: triage per CLAUDE.md "Fixing Failing Workflows".
2. **Look at the wake-up dialog in a browser** (multitier, with the backend stopped or slow so it stays on "Waking up…"). Check desktop width and the phone layout (≤600 px), in EN and DE ("Wird aufgeweckt…" is the longest status). ERP / Tax / Clock names must be readable; the status may be cut with "…".

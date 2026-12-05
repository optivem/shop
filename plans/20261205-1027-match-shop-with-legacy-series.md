# 2026-12-05 10:27:26 UTC — Match Shop with the legacy acceptance testing series on Substack

**Issue:** optivem/shop#212

## TL;DR

**Why:** The Substack series *Acceptance Testing in Legacy Code with AI* (Parts 2–7) uses Shop's Place Order as its worked example, but Shop differs from what the articles show (no Dependencies sections, a shared pre-seeded admin, different BR numbering, missing rounding/year-end/coupon-window criteria, a set-up Given against the real Tax, default stub mappings, no ERP-outage contract test). Readers should find in Shop what the articles show.
**End result:** Each gap is closed by its own sub-issue, in Java, .NET and TypeScript, with green pipelines; Shop keeps its extra features (shipping address, Quick order, admin refused, validation); optivem/substack#6 can link Shop's UC-001 from Parts 3, 4 and 6.

## Outcomes

- Every use case doc has a **Dependencies** section, and the README shows the dependency tree (Create Admin, Create Customer → Publish Coupon → Place Order ⇄ View Order) — #208.
- Every test that needs an admin creates its own through UC-014; the shared pre-seeded admin is no longer used by acceptance tests — #209.
- Place Order's business rules are numbered BR-1…BR-9 as in the article, Shop's own rules follow as BR-10/BR-11, and every old BR reference is updated — #210.
- Place Order has criteria and tests for rounding, year-end closing (23:58:59 placed / 23:59:00 fails; 2026-12-31T23:59:59Z fails / 2027-01-01T00:00:00Z placed) and coupon validity (valid-from, valid-to last second, usage limit) — #210 + #80.
- The shared Tax contract test has an empty Given; the exact rate stays in the stub-only test — #194.
- Stubs answer only what a test stubbed; an unstubbed call to ERP, Tax or Clock returns an error the test sees — #195.
- `ErpStubContractTest` has an `@Isolated` stub-only test for the ERP being unavailable — #203.
- All shop pipelines are green, including `meta-prerelease-stage.yml` and `meta-release-stage.yml`.

## ▶ Next executable step (resume here)

Run `/optivem:solve-issues optivem/shop#194`: give `BaseTaxContractTest` an empty Given in the latest suites only (Java, .NET, TypeScript); the legacy `mod11` copies stay as they are (decided by the user). Keep `hasTaxRateIsPositive()`; `TaxStubContractTest` (the exact-rate stub-only test) is unchanged. Gate: `./compile-all.sh`, then `gh optivem system-test run --sample` per language (java, dotnet, typescript). Done when #194 is closed and the pipeline run on its commit is green. (Step 3, #210 + #80, is committed: Place Order BRs renumbered BR-1…BR-11, new rounding (UC-001.17), year-end (UC-001.13) and coupon validity/usage-limit (UC-001.11) criteria and tests in all three languages; close #210 and #80 once its pipeline is green.)

## Steps

Each step is its own issue, worked with `/optivem:solve-issues optivem/shop#<N>`. Run them **one at a time, in this order** (#212: "one at a time"). Every code step follows the repo `CLAUDE.md` gate: `./compile-all.sh` passes, then `gh optivem system-test run --sample` per language (java, dotnet, typescript) passes, before commit. A step is done when its issue is closed and the pipeline run on its commit is green.

- [ ] Step 4: #194 — empty Given in `BaseTaxContractTest` (latest suites, three languages), keep `hasTaxRateIsPositive()`; `TaxStubContractTest` unchanged.
- [ ] Step 5: #195 — remove (or stop loading in test runs) the default mappings in `external-systems/stubs/mappings/`; tests that relied on them set their own givens; all suites pass. Run after Step 3 so the new #210 tests are already self-stubbing.
- [ ] Step 6: #203 — `@Isolated` stub-only ERP-unavailable test in `ErpStubContractTest` (three languages).
- [ ] Step 7: Confirm all pipelines are green (including the two meta workflows), tell optivem/substack#6 that UC-001 can be linked, then propose closing #212.

**Non-goals / invariants** (from #212; ask before doing any): Shop keeps shipping-country tax (#211), its own extension numbering, `@UC-001.n` tags, and the wording "the order is rejected"; no proof copies with source citations. Never delete `rehearsal/*` branches.

## Open questions

- #211 (country from the customer's profile): #212 recommends closing it, since Shop taxes by shipping country. Close it now, or keep it open as the alternative?
- #194: change the legacy `mod11` copies of `BaseTaxContractTest` too, or keep the legacy modules as they were? (Inferred; #194 asks this.)
- Step 5 ordering after Step 3 is my inference to avoid rewriting new #210 tests twice; fine?

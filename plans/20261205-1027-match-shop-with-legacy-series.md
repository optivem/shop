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

Step 7: merge the branch to `main`, then confirm all shop pipelines are green, including the latest runs of `meta-prerelease-stage.yml` and `meta-release-stage.yml`; tell optivem/substack#6 that UC-001 can be linked from Parts 3, 4 and 6; then propose closing #212. (Steps 4–6 are committed: #194 in 8a4e193, #203 in 93f85b7 and 52b2524, #195 in the commit that wrote this step; close each issue once the pipeline on its commit is green.)

## Steps

Each step is its own issue, worked with `/optivem:solve-issues optivem/shop#<N>`. Run them **one at a time, in this order** (#212: "one at a time"). Every code step follows the repo `CLAUDE.md` gate: `./compile-all.sh` passes, then `gh optivem system-test run --sample` per language (java, dotnet, typescript) passes, before commit. A step is done when its issue is closed and the pipeline run on its commit is green.

- [ ] Step 7: Confirm all pipelines are green (including the two meta workflows), tell optivem/substack#6 that UC-001 can be linked, then propose closing #212.

**Non-goals / invariants** (from #212; ask before doing any): Shop keeps shipping-country tax (#211), its own extension numbering, `@UC-001.n` tags, and the wording "the order is rejected"; no proof copies with source citations. Never delete `rehearsal/*` branches.

## Open questions

- #211 (country from the customer's profile): #212 recommends closing it, since Shop taxes by shipping country. Close it now, or keep it open as the alternative?

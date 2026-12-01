# 2026-11-03 13:35 UTC — Re-add the inner-loop pilot keys to gh-optivem-multitier-java.yaml

> **Unblocked.** The gh-optivem half is done: `TierSpec` accepts `inner-loop` (`mode`, `mutation-threshold`) and `paths.component-test` since gh-optivem v1.6.106 (commits `243953d3`, `326423e2`; latest release v1.6.108), and `install-gh-optivem` installs the latest release by default.

## TL;DR

**Why:** `cf2869ad` added `inner-loop: {mode: test-after}` and `paths.component-test` to the backend tier of `gh-optivem-multitier-java.yaml`, but the published gh-optivem rejected the key, so `3f658c5a` removed them again on 2026-11-03. The `build.gradle` (PIT) and `component-tests.yaml` parts of `cf2869ad` stayed in.
**End result:** shop's config has the keys back, and CI validates them with the new gh-optivem release.

## ▶ Next executable step (resume here)

Step 1.

## Steps

- [ ] Step 1: Restore the keys under `system.backend` in `gh-optivem-multitier-java.yaml`, as they were in `cf2869ad`, plus the mutation threshold:
  ```yaml
          inner-loop:
              mode: test-after
              mutation-threshold: 50
          paths:
              component-test: system/multitier/backend-java/src/componentTest/java/com/mycompany/myshop/backend
  ```
- [ ] Step 2: Verify. Run `gh optivem config validate -c gh-optivem-multitier-java.yaml` locally with the new gh-optivem version. Then push and confirm that `prerelease-pipeline-multitier-java` gets past its `check` job.

## Notes

- **Mutation threshold 50 (set 2026-11-05).** First full baseline from `multitier-backend-java-mutation-nightly` (run 41993634354, `--all`): 307 mutants, 164 killed = **53%**; 71 no-coverage; test strength 69%. The threshold sits just below the baseline so the changed-class gate starts green on current code. Ratchet it up as the nightly score rises.

# Agent Guidelines

This file is the one rules file every coding agent reads (Claude Code, Opencode, Codex, Cursor).

## Rehearsal branches and issues: keep permanently — NEVER delete

`rehearsal/*` branches (e.g. `rehearsal/69-reject-order-with-line-quantity-of-100`, `rehearsal/76-bug-order-cancellation-blackout-on-dec`) are kept **permanently** because they are used for student demos. Never delete them — not on the remote, not locally — and never propose them for cleanup, even when they look stale (months old, unmerged, far behind `main`). This applies to branch cleanups, stale-branch audits, and any helper script that prunes branches.

The same goes for the **issues** those branches implement (the `<N>` in `rehearsal/<N>-<slug>`): each carries the `rehearsal` label. Never delete them, never close them as done, obsolete, duplicate or not planned, and never rewrite them into a different story. Triage, issue cleanups and "delete idea #N" requests must skip any issue labelled `rehearsal`. When you create a new `rehearsal/*` branch, add the `rehearsal` label to its issue.

## Documentation: No GitHub Pages

Never enable GitHub Pages on this repo or on repos scaffolded from it. Docs live as plain markdown under `docs/`; link to them from the README using relative paths (e.g. `[Architecture](docs/architecture.md)`). GitHub renders markdown and Mermaid natively on github.com, which is sufficient for the dev audience and avoids the Pages workflow, `id-token: write` permissions, and deploy-time failures.

If you find yourself proposing a `pages.yml` workflow, a `build_type=workflow` Pages API call, or any `*.github.io` URL, stop and reconsider — the answer is always README + `docs/*.md` links.

## Covering a Legacy App

To cover a legacy app with acceptance tests, follow [docs/atdd/legacy-coverage.md](docs/atdd/legacy-coverage.md): it maps each `system-test-legacy` module (mod02 to mod11) to the step it demonstrates (pin behaviour, add clients, drivers, DSLs, stubs, an acceptance stage, contract tests).

## Shop and greeter match outside the domain

optivem/greeter is copied by `gh optivem init` and must keep shop's structure outside the domain. It matches shop except for the domain (the greeting use case, JSONPlaceholder, no sign-in). A general change (structure, tooling, workflows, conventions) made in this repo is made in optivem/greeter too, and the other way round.

## System-test kits name no other language

Each language's system-test kit (`system-test`, `system-test-legacy`) stands on its own: its comments name no other language, so a reader, or a student whose repo is copied from it, never needs another kit. Do not write "mirrors Java's ..." or "as in .NET" in a comment; describe the behaviour itself.

## Pre-Commit Verification

Before committing any code changes, always verify compilation locally. The default is to run `gh optivem compile --all-configs` from the repo root — it fans out over the `gh-optivem-*.yaml` configs in the repo root and compiles every project those configs declare, across all three languages, then prints a pass/fail summary. Never commit code that does not compile.

Coverage is enforced, not assumed: before compiling anything, the command enumerates the project directories under `system/`, `system-test/`, `system-test-legacy/`, and `external-systems/` and fails if any of them is claimed by no config — and fails equally if a config declares a path that no longer exists. So a green run really does mean every project in the repo compiled. A project with no system under test is not exempt: it registers with its own `kind: component` config (see `gh-optivem-multitier-clean-java.yaml` for `system/multitier/backend-clean-java`), which `--all-configs` picks up like any other.

To run the compile and lint of the staged projects on every commit, install the pre-commit hook once with `gh optivem hooks install --pre-commit`.

If you only touched a single project, you can run that project's compile command directly instead of the full sweep:

- **Java** (monolith/multitier): `./gradlew build` in the project directory. For `system-test/java` and `system-test-legacy/java` the gate is `./gradlew testClasses` plus the `--sample` run below: its `./gradlew build` runs the whole system suite against a booted stack.
- **TypeScript** (monolith / multitier backend / frontend-react): `npm run typecheck` in the project directory — this is what CI runs. Never substitute `npx tsc --noEmit`: in frontend-react the script is `tsc -b` (project references, stricter test config), and `tsc --noEmit` passes code that CI rejects.
- **.NET** (monolith/multitier): `dotnet build && dotnet test` in the project directory, or in its `Tests` project (`system/monolith/dotnet/Tests`, `system/multitier/backend-dotnet/Tests`). `dotnet build` only compiles; it does not run the unit tests. `gh optivem compile --all-configs` compiles only and does not run `dotnet test`, so run it yourself for .NET changes.

Note that `./gradlew build` runs the unit tests, not just the compile — that test run is the gate, so never substitute a compile-only task for it (a rename can compile cleanly and still leave a stale test assertion behind).

### System Test Verification

After compilation passes, run system tests with `--sample` for each affected language before committing. From the repo root, substituting `<language>` ∈ {java, dotnet, typescript}:

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-monolith-<language>.yaml"
gh optivem system start
gh optivem system-test setup
gh optivem system-test run --sample
gh optivem system stop
```

This runs one sample test per suite across all test categories (smoke, acceptance, contract, e2e) to catch regressions without running the full suite. All sample tests must pass before committing.

For full-suite runs across all three languages (latest + legacy), use `gh optivem test --all-configs` from the repo root — see [CONTRIBUTING.md](CONTRIBUTING.md#running-system-tests).

Note that `gh optivem test --all-configs` deliberately does **not** cover `system/multitier/backend-clean-java`. System tests need a booted docker stack and the clean variant has no `docker/**/systems.yaml` to boot; it is exercised by its own commit-stage workflow (`test`, `componentTest`, `integrationTest`, `contractTest`, `checkstyleAll`) and locally via `gh optivem component-test run -c gh-optivem-multitier-clean-java.yaml`. Revisit if the clean variant ever gets a system stack.

### Local SonarCloud Analysis

To push a SonarCloud analysis from your machine, set `SONAR_TOKEN` and run `gh optivem sonar -c gh-optivem-<architecture>-<language>.yaml --project <project path>` (for example `--project system/monolith/java` or `--project system-test/typescript`). CI runs the same command.

## Fixing Failing Workflows

**Pipeline failures come first.** A failed optivem/shop workflow run is the highest-priority work: it pre-empts whatever else is in flight (meta-plan units, plan work, feature work). During long runs, check `gh run list` for failures between units, and triage any failure before starting the next unit. Fix it autonomously (diagnose, fix, commit via the commit skill, push, re-dispatch) without asking per step; still stop for destructive or third-party-visible actions. A transient failure (network reset, runner hiccup) gets one rerun of the failed jobs; a real defect goes through the sequence below.

**Always check the verification workflows explicitly.** `meta-prerelease-stage.yml` and `meta-release-stage.yml` run on a schedule or by dispatch, so their failures quickly fall out of a plain `gh run list -L N`. Every pipeline check (between units, at session start, before reporting "no failures") must include the latest run of each by name:

```bash
for w in meta-prerelease-stage.yml meta-release-stage.yml; do gh run list -w "$w" -L 1 --json databaseId,conclusion,headSha,createdAt; done
```

A latest run that is `failure` counts as a red pipeline even if it is days old. Drill into its inner runs (`gh run view <id> --log-failed`, then the `run <id>) completed with conclusion` lines) down to the failing job. Never dispatch into a workflow's concurrency group while a meta run is using it: that cancels the meta run's inner run and shows up as a false failure.

Before treating a red inner run as "the fix didn't work", check which commit it really tested: read its `commit-sha:` or `HEAD is now at` log line (or the `[sha:...]` in its run name). The `headSha` that `gh run list` shows is the dispatch ref, not the tested SHA, so an inner run dispatched after a fix landed can still be testing the commit the meta run started on.

When fixing a failing CI workflow, always follow this sequence:

1. **Reproduce locally first**: Before making any code changes, run `gh optivem system-test run` locally with the appropriate flags to reproduce the failure. Report whether the failure was reproduced or not.
2. **Check all languages for the same issue**: The shop repo has parallel implementations in .NET, Java, and TypeScript. When a test fails in one language, check the equivalent test in the other languages for the same problem or inconsistency. Fix all affected languages, not just the one that failed.
3. **Test locally after fixing**: After applying the fix, run `gh optivem system-test run` again locally to verify the fix works.
4. **Then commit**: Only commit and push after local verification passes.

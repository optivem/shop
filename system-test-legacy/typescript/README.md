# System Test, legacy suites (TypeScript)

The `legacy` (mod02 to mod11) suites used by the course's migration exercises. A team that copies the template for a real product does not need them: delete this folder, `system-test/typescript` builds and runs on its own.

Unlike the Java and .NET legacy projects, this one carries its own copy of the test kit (`src/testkit`, `config`). The legacy tests import the kit by relative path, and Playwright fails when a test file and the kit it imports load two different installs of `@playwright/test`, which a cross-folder reference would cause. When the kit in `system-test/typescript` changes, the copy is updated by hand; the legacy suites are frozen course material, so that is rare.

## Running

From the repo root, point `GH_OPTIVEM_CONFIG` at the legacy variant yaml, then run the verbs as for the latest suites:

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-monolith-typescript-legacy.yaml"
gh optivem system start
gh optivem system-test setup
gh optivem system-test run
```

`gh optivem system-test run --sample` runs one sample test per suite. Compile only: `npm ci` then `npm run typecheck` in this folder.

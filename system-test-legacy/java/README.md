# System Test, legacy suites (Java)

The `legacy` (mod02 to mod11) suites used by the course's migration exercises. A team that copies the template for a real product does not need them: delete this folder, `system-test/java` compiles and runs on its own.

The project has no copy of the test kit. `build.gradle` compiles the sources of `system-test/java` in place (`src/main`, the `commons` package of `src/test`, and the test resources), so a fix to the kit lands in both projects. `system-test/java` never refers to this project.

## Running

From the repo root, point `GH_OPTIVEM_CONFIG` at the legacy variant yaml, then run the verbs as for the latest suites:

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-monolith-java-legacy.yaml"
gh optivem system start
gh optivem system-test setup
gh optivem system-test run
```

`gh optivem system-test run --sample` runs one sample test per suite. Compile only: `./gradlew testClasses` in this folder.

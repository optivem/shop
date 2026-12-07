# System Test, legacy suites (.NET)

The `Legacy` (Mod02 to Mod11) suites used by the course's migration exercises. A team that copies the template for a real product does not need them: delete this folder, `system-test/dotnet` builds and runs on its own. These suites are read-only course reference material; do not add tests here.

The project has no copy of the test kit. `SystemTests/SystemTests.csproj` references the `Dsl.Core`, `Driver.Adapter` and `Common` projects of `system-test/dotnet` and compiles that project's test commons, configuration loader and settings files in place. `system-test/dotnet` never refers to this project.

## Running

From the repo root, point `GH_OPTIVEM_CONFIG` at the legacy variant yaml, then run the verbs as for the latest suites:

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-monolith-dotnet-legacy.yaml"
gh optivem system start
gh optivem system-test setup
gh optivem system-test run
```

`gh optivem system-test run --sample` runs one sample test per suite. Compile only: `dotnet build` in this folder.

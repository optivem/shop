# Contributing

How to verify changes locally and make schema changes safely.

- [Prerequisites](#prerequisites)
- [Running system tests](#running-system-tests)
- [Schema changes](#schema-changes)

## Prerequisites

Install these tools locally, matching the versions CI uses. `./compile-all.sh` and the system tests build every language, so a missing SDK fails the build.

| Toolchain | Version | Install (Windows) |
|---|---|---|
| .NET SDK | 11 | `winget install Microsoft.DotNet.SDK.11` |
| JDK | 21 | `winget install Microsoft.OpenJDK.21` |
| Node.js | 26 | `winget install OpenJS.NodeJS.LTS` |
| Docker | — | Docker Desktop |
| gh CLI | — | `winget install --id GitHub.cli -e`, then `gh auth login` |
| gh optivem extension | — | `gh extension install optivem/gh-optivem` (after the gh CLI) |

A .NET SDK older than 11 fails with `NETSDK1045` ("does not support targeting .NET 11.0").

For cloud work (`setup-gcp.sh`, reading Cloud Run logs, `docs/operations/*`) you also need these optional tools:

| Tool | Install (Windows) | Then |
|---|---|---|
| gcloud CLI | `winget install --id Google.CloudSDK -e` | `gcloud auth login` |
| Terraform | `winget install --id Hashicorp.Terraform -e` | |
| neonctl | `npm i -g neonctl` | `neonctl auth` |
| jq | `winget install --id jqlang.jq -e` | |

Run `./check-prereqs.sh` to check all of the above at once: it prints the version of each tool it finds, the install command for anything missing or on the wrong version, and the login/start command for anything installed but not ready, and exits non-zero only when a required tool is missing. `./check-prereqs.sh --cloud` checks only the cloud tools, all as required (`setup-gcp.sh` runs it). The [devcontainer](.devcontainer/README.md) has every tool pre-installed.

## Running the system locally — `run-local.sh`

To click through a change in the browser, without tests:

```bash
./run-local.sh dev     # stack in Docker + hot-reloading frontend on http://localhost:5173 (best for UI work)
./run-local.sh         # whole stack in Docker, built from your working copy (http://localhost:3311)
./run-local.sh down    # stop it
```

Both take an optional `<architecture> <language>` (default `multitier typescript`, e.g. `./run-local.sh up monolith java`).
Only the `real` stack is started; for tests use `gh optivem system start` below.

## Running system tests

The `gh optivem` CLI extension orchestrates the docker-compose stacks and runs
the test suites. Install it once with:

```bash
gh extension install optivem/gh-optivem
```

### All languages at once — `test-all.sh`

From the repo root:

```bash
./test-all.sh -a monolith
```

Runs both **latest** and **legacy** suites across all three languages (.NET,
Java, TypeScript) sequentially, prints a per-language / per-phase summary, and
exits non-zero on any failure.

Useful flags:

- `-l dotnet,java` — run only a subset of languages
- `-a multitier` — run against the multitier architecture instead of monolith
- `--restart` — pass `--restart` through to `gh optivem system start`: on top
  of the plain start, which always rebuilds, it force-recreates every
  non-persistent service (reloads WireMock mappings, re-runs Flyway) while
  postgres and its volume keep running (opt-in; needed for `--external-only`)

Before the first phase the script stops the other architecture's stacks (all
three languages), since monolith and multitier use the same host ports; so
switching between `-a monolith` and `-a multitier` needs no manual
`docker compose down`.

After each phase (latest, then legacy, per language) the script runs
`gh optivem system stop` with that phase's config, so stacks don't pile up and
eat memory. A trap does the same if the run is cut off (Ctrl+C / SIGTERM), and
the script's exit code is preserved.

After each language the script also stops the Gradle daemons and the .NET build
server, so they don't hold memory for the next language. The cross-language
directions (each language's tests against every other language's system) are not
run here: `cross-lang-system-verification.yml` runs them in CI.

**UI suites need a fresh stack.** Each UI suite run needs a fresh
`gh optivem system start --restart` (or a restart between UI suites): on a stack
that has already served a UI suite, the next UI run can fail with no code
change. `test-all.sh` starts a stack per phase, so it is not affected; when you
run UI suites by hand, restart in between. Whether the cause is Docker Desktop
port forwarding (try Playwright in a container, or a Linux host) is still open.

This is the preferred entry point for verifying cross-language changes.

**Low memory / running from Claude Code.** `./test-all.sh -a multitier` can be
killed partway through by Claude Code's background-shell memory reaper (seen
twice, even starting with ~7.6 GB free; `-a monolith` finishes). Any one of
these avoids it:

- run multitier one language at a time: `./test-all.sh -a multitier -l <lang>`
- run it from a terminal outside Claude Code
- start Claude Code with `CLAUDE_CODE_DISABLE_BG_SHELL_PRESSURE_REAP=1`

### Single language — `gh optivem system-test run`

Point `GH_OPTIVEM_CONFIG` at the variant yaml at the repo root, then run the
commands without per-flag overrides. Substitute `<language>` ∈ {java, dotnet,
typescript} and `<architecture>` ∈ {monolith, multitier}:

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-<architecture>-<language>.yaml"

# Bring up the docker-compose stacks
gh optivem system start

# Prepare the test harness (npm ci / gradle compile / dotnet build, depending on language)
gh optivem system-test setup

# Run the latest suites
gh optivem system-test run

# Or a fast smoke (one sample per suite)
gh optivem system-test run --sample

# Stop when done
gh optivem system stop
```

The legacy suites live in their own projects, `system-test-legacy/<language>`. To run them, switch the env var to the `-legacy` sibling and re-run setup (legacy has its own setupCommands block):

```pwsh
$env:GH_OPTIVEM_CONFIG = "gh-optivem-<architecture>-<language>-legacy.yaml"
gh optivem system-test setup
gh optivem system-test run
```

Use this when iterating on a single language, or for the `--sample`
pre-commit verification described in [CLAUDE.md](CLAUDE.md).

Do **not** substitute `./gradlew test`, `mvn test`, `dotnet test`, or `npm
test` — these wrappers manage Docker containers and per-suite environment
variables that the raw toolchain does not.

### Isolated vs parallel tests

The acceptance and stub contract suites come in two partitions per channel:
`acceptance-parallel-<channel>` / `contract-stub` and
`acceptance-isolated-<channel>` / `contract-stub-isolated` (see `suites` in each
`system-test/<language>/tests.yaml`; the legacy suites have their own in
`system-test-legacy/<language>/tests.yaml`). The split controls parallelism *within*
one suite run:

- **Parallel (non-isolated)** tests run concurrently, several test classes or
  files at once, for speed. They may share the running system, so each one
  creates its own data (its own orders, coupons, customers) and never changes
  anything another test reads.
- **Isolated** tests change state that every test shares: the clock (a
  scenario sets the time to place an order "on Dec 31"), the ERP stub's product
  list, a stub taken down, the shared test customer's profile. Run next to
  other tests, they would make those tests flaky, and two of them would clash
  with each other. So they run on their own, one at a time.

Isolated classes and files are named `*IsolatedTest` (`*-isolated-test` in
TypeScript) and should say which shared state they touch (e.g.
`@Isolated("sets the shared clock ...")` in Java, a comment above the
`@isolated` describe in TypeScript). When a new test touches shared state, mark
it isolated; otherwise leave it in the parallel partition.

How each language marks and runs them:

| Language | Marker | Parallel suite | Isolated suite |
|----------|--------|----------------|----------------|
| Java (JUnit, Gradle) | `@Isolated` (`com.optivem.testing`), selected with `-DincludeTags=isolated` / `-DexcludeTags=isolated` | `maxParallelForks = availableProcessors / 2` | `maxParallelForks = 1` and JUnit parallel execution disabled (`build.gradle`, `test` task) |
| TypeScript (Playwright) | `test.describe('@isolated', ...)` with `mode: 'serial'`, selected with `--grep @isolated` / `--grep-invert @isolated` | `fullyParallel`, default workers (`playwright.config.ts`) | `--workers=1` |
| .NET (xUnit) | `[Collection("Isolated")]` + `[Trait("Category", "isolated")]`, selected with `--filter Category=isolated` / `Category!=isolated` | test collections in parallel (`xunit.runner.json`) | all isolated classes share the one `Isolated` collection, so they run one after another |

### Resetting local stack data

Local stacks keep their Postgres data between runs, also across
`gh optivem system start --restart`: it lives in the named docker volumes
`my-shop-stub_postgres-data` and `my-shop-real_postgres-data`, and every
language and architecture shares the same two (the compose project names are
`my-shop-stub` / `my-shop-real` everywhere). Over many runs they fill up with
test orders and coupons (5k+ orders seen), which slows the admin list pages and
makes a local run differ from CI, where every runner starts empty.

To start from an empty database:

```bash
gh optivem system stop                     # compose down; Keycloak's dev DB lives in its container, so this resets users too
docker ps --filter name=my-shop            # must print no containers
docker volume rm my-shop-stub_postgres-data my-shop-real_postgres-data
gh optivem system start --restart          # db-migrate re-creates the schema
```

`docker volume rm` refuses while a container still uses the volume; stop every
stack first (each `GH_OPTIVEM_CONFIG` you started). Nothing else needs a
reset: the WireMock stubs and simulators keep their state in memory only.

## Line endings

The root [`.gitattributes`](.gitattributes) is the single source of truth: LF everywhere, CRLF for `*.bat` and `*.cmd`, and binary types declared explicitly. Don't add nested `.gitattributes` files. When you add a new binary type, declare it in the root file. The `check-line-endings` workflow fails otherwise.

On Windows, clone inside WSL or the dev container rather than on the Windows filesystem, so scripts keep their LF endings and run in Linux.

`git status` can't show line-ending drift, because with `eol=lf` a CRLF file on disk counts as unmodified. Check with `git ls-files --eol` instead:

```bash
git ls-files --eol | grep -E 'w/crlf.*eol=lf|w/lf.*eol=crlf'
```

To recover a stale checkout, first commit or stash your work, because this discards local changes. Then rewrite every file:

```bash
git rm --cached -r -q . && git reset --hard
```

## Schema changes

How to change the shop database schema safely.

The shop has a single canonical schema in `system/db/migrations/`, applied to every Postgres instance by the `db-migrate` Flyway sidecar before any app starts. All six SUT implementations (3 languages × 2 architectures) are pure schema consumers — none of them create, drop, or alter tables on boot.

Every schema change is a new SQL migration file. Read this whole section before opening a PR that touches `system/db/migrations/`.

### 1. Forward-only doctrine

No `U__*.sql` undo files. The Flyway undo feature is treated as if it doesn't exist. The sidecar runs with `FLYWAY_CLEAN_DISABLED=true` so a misconfigured CI step cannot wipe a schema.

**Recovery from a bad migration is a new forward migration, never a reversal.** If `V20260601120000__add_email.sql` was wrong, the fix is `V20260601153000__drop_email.sql` or `V20260601153000__fix_email.sql`. Don't edit the original file once it has run anywhere — Flyway stores its checksum in `flyway_schema_history` and will refuse to run again with a mismatch.

Why forward-only:

- A down migration that drops a column also deletes the data the previous app version wrote there. There is no `reverse(ALTER TABLE … DROP COLUMN x)` that brings the data back.
- Forward-only forces every migration to be safe-by-construction at write time, when you still have the context, rather than relying on a hypothetical reversal step at incident time.
- Tools that offer undo (Flyway undo, EF Core `Down()`, ActiveRecord `down`) are footguns in any environment with real data. The Postgres community has been clear about this for years.

### 2. App rollback ≠ schema rollback

Apps roll back via the platform — `kubectl rollout undo`, `docker compose up` with the previous image, blue/green flip. Seconds, no data risk.

The schema does not roll back. The previous app version runs against the current schema by design.

This only works if every migration preserves the previous app version's invariants. The table below summarises the common change types.

| Change type        | Wrong (couples to one app version)             | Right (rollback-safe)                                                  |
|--------------------|------------------------------------------------|------------------------------------------------------------------------|
| Add column         | `ADD COLUMN x NOT NULL` (old code can't write) | `ADD COLUMN x DEFAULT 0` (old code keeps working)                      |
| Rename column      | `RENAME COLUMN a TO b` (old code can't find a) | Add `b` → dual-write → migrate readers → drop `a` (multi-step)         |
| Drop column        | `DROP COLUMN a` (old code still reads a)       | Stop writing → wait → stop reading → drop (multi-step)                 |
| Tighten constraint | `ALTER … SET NOT NULL` (old code writes NULL)  | Add tolerant default → backfill → tighten                              |

The right-hand column is the **expand-contract pattern**: every change is split into safe steps that each leave both the previous and the new app version functional.

### 3. Expand-contract worked examples

#### Renaming a column (`old_name` → `new_name`)

1. **Expand.** Add `new_name` alongside `old_name`. Both nullable, no constraints yet.
2. **Dual-write.** Update the app to write to both columns. Deploy.
3. **Backfill.** Migration that copies `old_name` → `new_name` for existing rows.
4. **Migrate readers.** Update the app to read from `new_name`. Deploy.
5. **Stop writing the old name.** Update the app to stop writing `old_name`. Deploy.
6. **Contract.** Drop `old_name`.

Five or six migrations across multiple deploys. Every intermediate state is rollback-safe.

#### Dropping a column

1. **Stop writing it.** Deploy.
2. **Wait.** Confirm no traffic still depends on it (logs, metrics, retention window for in-flight requests).
3. **Stop reading it.** Deploy.
4. **Contract.** Drop the column.

#### Tightening a constraint (`NULL`-able → `NOT NULL`)

1. **Add a tolerant default.** `ALTER COLUMN … SET DEFAULT …` so new writes can't insert NULL.
2. **Backfill.** Update any existing NULL rows to the default value.
3. **Contract.** `ALTER COLUMN … SET NOT NULL`.

### 4. PR checklist

Before merging a PR that touches `system/db/migrations/`:

- [ ] One new SQL file per logical migration, named `V{YYYYMMDDHHMMSS}__{description}.sql`.
- [ ] The migration preserves the previous app version's invariants (see the rollback-safety table above), or is part of a documented expand-contract sequence.
- [ ] The migration does not edit a previously released migration file (checksums are forever).
- [ ] If renaming a column or table, you are doing it in expand-contract steps and not all at once.
- [ ] Local verification: `docker compose down -v && docker compose up` from at least one of the six stack/mode pairings boots cleanly and `flyway_schema_history` shows `success=t` for the new entry.

### 5. Open work

- **Previous-version smoke test** is not yet implemented. The shop has no production deploys today, so rolling-deploy safety is theoretical. When shop adopts release tagging for deploys, add a CI job that runs the previous release's image against the current migration set. Until then, rollback-safety is enforced by review against the table above.

### References

- Humble & Farley, *Continuous Delivery*, ch. 12 ("Managing Data")
- Sadalage & Fowler, *Refactoring Databases* — full expand-contract catalogue
- Origin incident: Issue #61 acceptance retry (rehearsal-20260513), `coupons.used_count` NULL constraint
- Migration set conventions: [`system/db/migrations/README.md`](system/db/migrations/README.md)

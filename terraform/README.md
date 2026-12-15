# GCP Infrastructure with Terraform

This directory contains the Terraform configuration and helper scripts that set up the GCP and Neon infrastructure of the repo's system, including:

- **GCP Project** with automatic naming
- **Workload Identity Federation** for GitHub Actions authentication
- **Secret Manager** for the database credentials and, with sign-in, the Keycloak admin password and the production monolith's client and session secrets
- **IAM bindings** for GitHub Actions deployment
- **Neon Postgres** project with one database per variant (created by `neonctl`, not Terraform; none with `database.provider: none`, see [Database providers](#database-providers))
- **Billing kill-switch**: a budget, a Pub/Sub topic and a Cloud Function that unlinks billing at about $5 (see [Cost](#cost))

## Quick Start

### Prerequisites

- `terraform` CLI (v1.0+) — [Install](https://www.terraform.io/downloads)
- `gcloud` CLI — [Install](https://cloud.google.com/sdk/docs/install)
- `gh` CLI — [Install](https://cli.github.com)
- `neonctl` — pinned by `NEONCTL_VERSION` in [neon.sh](neon.sh); falls back to `npx` if it is not installed
- `jq`, `yq` ([mikefarah/yq](https://github.com/mikefarah/yq#install) v4, reads `cloud.yaml`) and Node.js
- `psql` (the PostgreSQL client), only for `./setup-gcp.sh --env acceptance|qa|production` with Neon: it sets up the environment's own database role (see [One project per environment](#one-project-per-environment---env))
- GCP account with active billing and a Neon account

The [dev container](../.devcontainer/README.md) has all of these.

### Setup (Automated)

From the repo root:

```bash
# Step 1: Authenticate
gh auth login
gcloud auth login --no-launch-browser
neonctl login   # or: export NEON_API_KEY=<key>

# Step 2: Run setup script
./setup-gcp.sh
```

The script will:
1. Check prerequisites
2. Find or create the shared Terraform state project and bucket
3. Initialize Terraform and show a plan
4. Apply it, prompting first if the plan changes or deletes existing resources (`--yes` skips the prompt)
5. Point Application Default Credentials at the new project as their quota project (skipped without ADC)
6. Configure GitHub repository variables
7. Create the Neon project and the variant databases (a variant added later gets its databases on the next run)
8. Store the Neon credentials and, with sign-in, the Keycloak admin password in Secret Manager (the password is generated unless `KC_ADMIN_PASSWORD` is set)
9. Report any missing GitHub secrets (`GHCR_TOKEN`, `WORKFLOW_TOKEN`, and with sign-in `KEYCLOAK_TEST_ADMIN_CLIENT_SECRET`: the acceptance realm's system-test admin service account, which the system tests create customers with)

### Cloud settings (`cloud.yaml`)

`cloud.yaml` in the repo root holds the system's cloud settings. `./setup-gcp.sh`, `./teardown-gcp.sh` and the cloud pipelines read it through one reader, [cloud-settings.sh](cloud-settings.sh) (with `yq`), which checks the whole file first and stops on a mistake (an unknown key, an unsupported provider, a value of the wrong form). Without `cloud.yaml` every key takes its default, so a system that has none yet works as before.

**Running the scripts from another folder (`CLOUD_REPO_ROOT`).** The scripts find the repo next to themselves: `cloud.yaml`, the `setup-gcp.local.sh` / `teardown-gcp.local.sh` hooks, the `docker/keycloak/Dockerfile` sign-in check and the `.tmp/logs` run logs. To run them from a copy in another folder (e.g. a bundle unpacked to a temp folder), set `CLOUD_REPO_ROOT` to the repo's root and they read all of those from there: `CLOUD_REPO_ROOT="$PWD" /path/to/copy/setup-gcp.sh`. Unset, it is the scripts' own folder, so a run in place works as before. `setup-gcp.sh`, `teardown-gcp.sh`, `check-prereqs.sh` and `terraform/cloud-settings.sh` read it (`setup-custom-domains.sh` reads no repo file). [cloud-settings.test.sh](cloud-settings.test.sh) checks it.

```yaml
system: shop
database:
  provider: neon
  region: aws-us-east-2
auth:
  provider: keycloak
  domain: shop-auth.example.com
defaults:
  gcp-region: us-central1
  kill-switch-amount: 5
  cloud-run: { memory: 1Gi, cpu: 1, min-instances: 0 }
environments:
  acceptance: { domain: shop-acc.example.com, auth-domain: shop-acc-auth.example.com }
  e2e: { domain: shop-e2e.example.com }
  qa: { domain: shop-qa.example.com }
  production: { domain: shop.example.com }
```

The top level is one per system and never changes per environment; `defaults` holds what an environment may change; each section under `environments` overrides only what differs, in practice its `domain`.

| Key | Default | Meaning |
|-----|---------|---------|
| `system` | the repo name (lowercase, up to 14 chars) | System name, 4-14 chars: prefixes the GCP project, Cloud Run services, secrets and databases (see [Naming](#naming)). |
| `database.provider` | `neon` | Where the databases live: `neon`, or `none` for a system without a database (see [Database providers](#database-providers)). One per system, not per environment. Anything else stops the setup and the pipelines. |
| `database.region` | `aws-us-east-2` | Neon region of the one Neon project (closest to `us-central1`); used when the project is created. Not used with `none`. |
| `auth.provider` | detected: `keycloak` when `docker/keycloak/Dockerfile` exists, else `none` | Sign-in: `keycloak` or `none` (see [Systems without sign-in](#systems-without-sign-in-keycloak)). Set, it must match the Dockerfile: `keycloak` without it, or `none` with it, stops the setup and the pipelines. |
| `auth.domain` | none (run.app) | Custom domain of the Keycloak of the main project, which every environment without an `auth-domain` of its own signs in against; `keycloak` only. |
| `defaults.gcp-region` | `us-central1` | GCP region of the project and its Cloud Run services (Terraform `region`; the pipelines read it as `GCP_REGION`). An environment may override it. |
| `defaults.kill-switch-amount` | `5` | Monthly cost (billing account currency) at which billing is unlinked (see [Kill-switch](#kill-switch)). One for every environment: an environment may not override it. |
| `defaults.cloud-run.memory` | `1Gi` | Memory of the system (monolith) or backend (multitier) service. An environment may override it. |
| `defaults.cloud-run.cpu` | `1` | CPU of the system or backend service. An environment may override it. |
| `defaults.cloud-run.min-instances` | `0` | Minimum instances of the system, backend and frontend services: 0 scales to zero (cold, $0 when idle), production too. An environment may override it (see [What would start costing money](#what-would-start-costing-money)). |
| `environments.<env>.domain` | none (run.app) | Custom domain of that environment's frontend: `acceptance` (the acceptance stage's stub stack), `e2e` (its real stack), `qa`, `production`. |
| `environments.<env>.auth-domain` | `auth.domain` | Custom domain of that environment's own Keycloak, for an environment in its own GCP project (`./setup-gcp.sh --env <env>`), which deploys its own Keycloak there: a Keycloak (and its domain mapping) lives in one project. `acceptance`, `qa`, `production`; not `e2e`, which signs in against the acceptance environment's Keycloak. `keycloak` only, like `auth.domain`. |
| `environments.<env>.gcp-region`, `.cloud-run` | `defaults` | That environment's own value. Not for `e2e`, which runs in the acceptance environment's project with its settings: `e2e` takes only `domain`. |

Fail fast: `database` or `auth` under an environment (they are one per system), `kill-switch-amount` under an environment, and any key not in the table.

**Who reads what.** `./setup-gcp.sh --env <env>` uses that environment's section over `defaults` (without `--env`: `defaults`, and the domains of every environment); with `--env` it maps only that environment's domains (`acceptance` also maps `e2e`), and the environment's Keycloak domain (its `auth-domain`, else `auth.domain`). The setup passes the region to Terraform and the domains to `setup-custom-domains.sh`, which stores them as the `GCP_REGION` and `*_DOMAIN` GitHub variables the pipelines read, so a changed region or domain takes effect after a re-run of the setup. The pipelines read `cloud.yaml` themselves for sign-in (the `detect-keycloak` action) and the Cloud Run sizes (the `cloud-settings` action, in the deploy jobs of `_acceptance-stage.yml` and `_deploy-stage.yml`). `./teardown-gcp.sh` reads `system` when the Terraform state has none.

**Migration notes: the old overrides are gone.** `SYSTEM_NAME`, `KEYCLOAK` and `ACC_DOMAIN` / `E2E_DOMAIN` / `QA_DOMAIN` / `PROD_DOMAIN` / `KEYCLOAK_DOMAIN` given as environment variables to `./setup-gcp.sh` (`SYSTEM_NAME` to `./teardown-gcp.sh` too), and the repository variable `KEYCLOAK` read by the `detect-keycloak` action, no longer override `cloud.yaml`: the scripts and the action read only `cloud.yaml` (`system`, `auth.provider`, `environments.<env>.domain`, `auth.domain`). Move any such value into `cloud.yaml`, then delete the repository variable `KEYCLOAK` if you set one (`gh variable delete KEYCLOAK`). The `SYSTEM_NAME` and `*_DOMAIN` repository variables that remain are what `./setup-gcp.sh` and `setup-custom-domains.sh` write for the pipelines, not inputs. `BILLING_KILL_SWITCH_AMOUNT` stays an override for one run, to restore billing after the kill-switch fired (see [Kill-switch](#kill-switch)). `FLAVORS` is not a setting in `cloud.yaml`: it stays an environment variable of `./setup-gcp.sh`.

### Database providers

`database.provider` in `cloud.yaml` picks where the system's databases live, once for the whole system:

- **`neon`** (the default, $0 on Neon's free plan): one Neon project named after the system, one database per stack (see [Naming](#naming)), credentials in the `<system>-db` secret. [neon.sh](neon.sh).
- **`none`**: a system without a database. The setup creates no Neon project, no databases and no `<system>-db` secret (Terraform: `-var="database_provider=none"`), and needs no Neon login; the teardown has no databases to delete. In the pipelines (`_acceptance-stage.yml`, `_deploy-stage.yml`) the deploy jobs skip reading the credentials and the migrations, and the services get no `POSTGRES_*` or `PGSSLMODE` settings. Keycloak keeps its realms in the system's database, so `none` needs `auth.provider: none` (the setup and the pipelines stop otherwise).

Adding a provider (e.g. Cloud SQL) means one new file, `terraform/<provider>.sh`, defining the four functions [database.sh](database.sh) lists (`db_check_auth`, `db_provision`, `db_find`, `db_delete`), and its name in `CS_DB_PROVIDERS` in [cloud-settings.sh](cloud-settings.sh). The scripts call only those functions; the pipelines read the same `<system>-db` secret (`{host, port, user, password}`), so they need no change for another Postgres provider.

Switching an existing system from `neon` to `none` makes the next plan delete its `<system>-db` secret; `./setup-gcp.sh` lists the delete and asks before applying it (unless `--yes`). The Neon project stays: delete it in the Neon console once nothing needs its data.

### Systems without sign-in (Keycloak)

Keycloak is optional: `auth.provider` in `cloud.yaml` (`keycloak` or `none`) says whether a system has sign-in; unset, `./setup-gcp.sh` detects it: a system has sign-in when `docker/keycloak/Dockerfile` exists. (Terraform: `-var="keycloak=false"`; unset, Terraform detects it the same way.) Without sign-in the setup creates no `<system>_keycloak` database, no `<system>-keycloak-admin-password`, `<system>-monolith-client-secret` or `<system>-monolith-session-secret` secret, and does not ask for `KEYCLOAK_TEST_ADMIN_CLIENT_SECRET`. Leave `auth.domain` unset for such a system (the setup refuses it with `auth.provider: none`).

The pipelines follow the same switch, so a system without sign-in runs shop's workflows with no Keycloak. The `detect-keycloak` action (`.github/actions/detect-keycloak`) computes it once per workflow run from the checkout's `cloud.yaml`, with the same reader and checks as `./setup-gcp.sh` (unset `auth.provider` or no `cloud.yaml`: true when `docker/keycloak/Dockerfile` exists). Every workflow reads that one output (`has-keycloak`). With it false:

- no Keycloak image is built (`build-shared-images`, `keycloak: false`), deployed (`deploy-keycloak` jobs and the quick deploy) or scanned (`supply-chain.yml`, `compose-drift.yml`);
- the deploy and acceptance stages pass no sign-in settings to the system (no `AUTH_*` variables, no `KEYCLOAK_*` frontend variables, no `<system>-monolith-client-secret` or `<system>-monolith-session-secret` via `--set-secrets`), and the smoke and acceptance `systems.yaml` list no Keycloak component;
- the system tests get no `KEYCLOAK_URL_*` or `KEYCLOAK_TEST_ADMIN_*` variables, so auth stays opt-out, and the load test gives k6 no `KEYCLOAK_URL`;
- `KEYCLOAK_TEST_ADMIN_CLIENT_SECRET` is not needed. With sign-in on, the acceptance stage fails with an `::error::` when it is missing, as before.

The realm and client names (`shop`, `shop-qa`, `shop-prod`, `shop-frontend`, `shop-monolith`, `shop-system-test-admin`) are still the literal names from `docker/keycloak/shop-realm.json`, its `.jq` filters, the Dockerfile and the system tests and app config in all three languages, so they do not follow `SYSTEM_NAME` yet; deriving them means renaming those files and code, which is a separate change.

Switching an existing system to `auth.provider: none` makes the next plan delete its three Keycloak secrets and their values; `./setup-gcp.sh` lists the deletes and asks before applying them (unless `--yes`).

To preview what a system gets, without changing anything: `terraform plan -var="github_repo=<owner>/<repo>" -var="billing_account_id=<id>"` (add `-var="keycloak=false"` for no sign-in).

### One project per environment (`--env`)

By default one GCP project holds every environment of the system (acceptance, QA, production). With `--env <name>` each environment gets its own, so it can be set up and torn down on its own:

```bash
./setup-gcp.sh --env acceptance
./setup-gcp.sh --env qa
./setup-gcp.sh --env production
./setup-gcp.sh --env my-scratch      # any other name: a scratch environment, free to set up and tear down
./teardown-gcp.sh --env my-scratch   # deletes only that environment
```

- **Names**: lowercase, `[a-z][a-z0-9-]{0,19}`. The same scripts and Terraform serve every environment; environments differ only in configuration: their section in [`cloud.yaml`](#cloud-settings-cloudyaml).
- **GCP project**: its own, ID `<system>-<random>` as before (an environment name in the ID would pass GCP's 30-character limit), display name `<system> <env>` and label `environment=<env>`.
- **Terraform state**: prefix `<owner>/<repo>/<env>` in the shared state bucket (see [State](#state)).
- **GitHub variables**: `GCP_PROJECT_ID`, `GCP_REGION`, `GCP_WORKLOAD_IDENTITY_PROVIDER` and `GCP_SERVICE_ACCOUNT` go on every GitHub Environment of that stage, which overrides the repo variables of the same name in the jobs that run there: `acceptance` → `acceptance` and `<architecture>-<language>-acceptance`; `qa` → `qa` and `<architecture>-<language>-qa`; `production` → `production`, `production-release` and `<architecture>-<language>-production`; a scratch name → a GitHub Environment of that name. A missing GitHub Environment is created; an existing one keeps its protection rules. `SYSTEM_NAME` and the domains stay repo variables.
- **Teardown** `--env` deletes the environment's project and its `GCP_*` GitHub Environment variables, never the GitHub Environments themselves (they may hold protection rules and secrets), the Neon project or the repo variables.
- **Database credentials** (Neon): `acceptance`, `qa` and `production` each get their own Neon role, `<system>_<env>`, which owns only that environment's databases: acceptance `_real` and `_stub`, QA `_qa`, production `_production`, and with sign-in its own Keycloak database (acceptance `<system>_keycloak_acceptance`, QA `<system>_keycloak_qa`, production the existing `<system>_keycloak`, so production's users stay). `CONNECT` on them is revoked from `PUBLIC`, the shared `neondb_owner` role and `neon_superuser` (every role neonctl creates belongs to it), so acceptance's credentials can't reach production's data. The role's credentials go into the environment project's `<system>-db` secret, which the pipelines of that environment read; its `keycloak_database` field tells the `deploy-keycloak` action which Keycloak database to use. Each run creates only its environment's databases. Needs `psql` (ownership and `CONNECT` are SQL, which neonctl can't run). A scratch environment keeps the shared role and every database.
- **Teardown**: `./teardown-gcp.sh --env acceptance|qa|production` also drops that environment's Neon role and the databases it owns (listed before you confirm; neonctl only, no `psql`). The Neon project, the other environments' roles and databases, and a scratch environment's shared ones stay; `./teardown-gcp.sh` without `--env` deletes the whole Neon project as before, and with `database.provider: none` there is nothing to drop.
- **Shared still**: the Neon project, and `SYSTEM_NAME`.

#### Moving environments set up before the per-environment database roles

An environment set up with `--env` before each got its own database role still holds the shared `neondb_owner` credentials. Once per environment, in the order acceptance, qa, production:

1. Re-run `./setup-gcp.sh --env <env>` (with the same `FLAVORS`). It creates the role `<system>_<env>`, moves the environment's existing databases to it with everything in them (tables, sequences, views, functions, types, schemas; data untouched), revokes `CONNECT` from the other roles, and replaces the `<system>-db` secret with the role's credentials. With sign-in, acceptance and QA get fresh, empty Keycloak databases: their realms are imported from `docker/keycloak` on Keycloak's first start, and QA users made by hand must be made again; production keeps `<system>_keycloak` and its users.
2. Run that environment's stages once, so every service (Keycloak included) starts with the new credentials: a service still running on the old ones loses its database connection until it is redeployed.
3. The other environments' databases (e.g. `_qa` and `_production` that an earlier acceptance run created) stay as they are until their own environment's run moves them; the old shared `<system>_keycloak` is production's from then on.

#### Moving a single-project system to one project per environment

1. Set up each environment next to the old project: `./setup-gcp.sh --env acceptance`, then `qa`, then `production`, each with every flavor the pipelines use (the default `FLAVORS` is all six; step 4 removes the repo-level variables a flavor left out would still need). Each new project gets its own secrets (Neon credentials, and with sign-in the Keycloak ones), created by the script.
2. Run each stage once (acceptance, QA, production) and check it deploys to its environment's project: the run's GCP project ID is the new one. The pipelines redeploy the Cloud Run services; nothing is copied from the old project.
3. Custom domains: remove each domain mapping from the old project first (a domain maps to one project at a time), then re-run `./setup-gcp.sh --env <env>` for the environment that owns it (its `domain` in `cloud.yaml`), and move the CNAME targets if they change.
4. Delete the old project, but not with `./teardown-gcp.sh` (no `--env`): that also deletes the Neon project, which the environments still use. Instead: `gcloud projects delete <old-project-id>`, `gh variable delete <name>` for the repo-level `GCP_PROJECT_ID`, `GCP_REGION`, `GCP_WORKLOAD_IDENTITY_PROVIDER` and `GCP_SERVICE_ACCOUNT`, and remove the old state file alone: `gcloud storage rm gs://<state-project>-tfstate/<owner>/<repo>/default.tfstate` (never a recursive delete of `<owner>/<repo>/`: the environments' states live under it; `gcloud projects list --filter=labels.purpose=terraform-state` names `<state-project>`). Deleting the project also discards its Secret Manager values (e.g. a generated Keycloak admin password); the new projects have their own. A deleted project can be restored for 30 days (`gcloud projects undelete`).

### Manual Terraform Usage

If you prefer to manage Terraform directly:

```bash
cd terraform

# Initialize (downloads providers, connects the remote state)
terraform init -backend-config="bucket=<state-project>-tfstate" -backend-config="prefix=owner/repo"

# Plan (shows what will be created)
terraform plan -var="github_repo=owner/repo" -var="billing_account_id=XXXXXX-XXXXXX-XXXXXX"

# Apply (creates resources)
terraform apply -var="github_repo=owner/repo" -var="billing_account_id=XXXXXX-XXXXXX-XXXXXX"

# Get outputs
terraform output
```

## Naming

Every name derives from `system` in [`cloud.yaml`](#cloud-settings-cloudyaml), or, unset, from the GitHub repo, so each system gets its own. For a repo `myorg/my-app`:

| What | Name |
|------|------|
| System name | `my-app` |
| GCP project | `my-app-<random 6 hex>` |
| Neon project | `my-app` |
| Secrets | `my-app-db`; with sign-in also `my-app-keycloak-admin-password`, `my-app-monolith-client-secret`, `my-app-monolith-session-secret` |
| Databases | `my_app_<arch>_<language>_<real\|stub\|qa\|production>` for every variant (`multitier`/`monolith` × `java`/`dotnet`/`typescript`, e.g. `my_app_multitier_java_real`); with sign-in also `my_app_keycloak` (with `--env`: production's; acceptance and QA get `my_app_keycloak_acceptance` and `my_app_keycloak_qa`) |
| Neon roles | `neondb_owner`, shared; with `--env acceptance\|qa\|production` also `my_app_acceptance`, `my_app_qa`, `my_app_production` |

Hyphens are valid in GCP names but not in unquoted Postgres identifiers, so database names replace them with underscores. The system name is limited to 14 characters because it prefixes Cloud Run service names, which are limited to 49 (e.g. `<system>-multitier-typescript-real-frontend`). The longest names, `<system>-multitier-typescript-production-{frontend,backend}`, leave only 8 (12 for multitier-dotnet): Terraform warns at plan time and the deploy fails early with the name if it's longer. The names can't simply be shortened, because the imported Keycloak realms (with sign-in) hold redirect URIs built from them.

## Variables

| Variable | Description | Required | Example |
|----------|-------------|----------|---------|
| `region` | GCP region; `gcp-region` in `cloud.yaml` for `./setup-gcp.sh` | No | `us-central1` |
| `github_repo` | GitHub repo in `owner/repo` format | Yes | `myorg/my-app` |
| `billing_account_id` | GCP billing account ID | Yes | `01ABCD-EFGHIJ-KLMNOP` |
| `system_name` | Overrides the name derived from the repo (4-14 chars); `system` in `cloud.yaml` for `./setup-gcp.sh` | No | `my-app` |
| `keycloak` | Whether the system has sign-in (Keycloak) and gets its secrets; unset: detected from `docker/keycloak/Dockerfile`. `auth.provider` in `cloud.yaml` for `./setup-gcp.sh` | No | `false` |
| `billing_kill_switch_amount` | Monthly cost (billing account currency) at which billing is unlinked; `kill-switch-amount` in `cloud.yaml` for `./setup-gcp.sh` | No | `5` |

Find your billing account ID:
```bash
gcloud billing accounts list
```

## Outputs

After applying, Terraform outputs:
- `project_id` — GCP project ID
- `region` — GCP region
- `workload_identity_provider` — WIF provider resource name
- `service_account_email` — GitHub Actions service account
- `runtime_service_account_email` — Cloud Run runtime service account
- `system_name` — prefix for Cloud Run services, secrets and databases

`./setup-gcp.sh` copies these to GitHub repository variables: `GCP_PROJECT_ID`, `GCP_REGION`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_SERVICE_ACCOUNT` and `SYSTEM_NAME`.

## State

Terraform state lives in GCS, not on your machine, so setup/teardown work from any clone:

- One **state project** per Google account, labelled `purpose=terraform-state` (created on first `./setup-gcp.sh` as `tfstate-<random>`, shared by every system scaffolded from this repo). The scripts create it, not Terraform, because it holds Terraform's own state; it also gives `gcloud` a project to run the billing lookup against, so setup works on an account with no projects.
- One versioned bucket in it, `gs://<state-project>-tfstate`; each repo uses prefix `<owner>/<repo>`, and each environment set up with `--env` the prefix `<owner>/<repo>/<env>`.
- `state-backend.sh` (sourced by both scripts) finds or creates them and runs `terraform init -backend-config=...`.

## Teardown

Remove the GCP project, the Neon project and the GitHub variables:

```bash
./teardown-gcp.sh
```

It asks you to type the GCP project ID before deleting anything, and is safe to re-run: with nothing left it prints "Nothing to tear down — already clean." The state project is kept for other systems. Use `./teardown-gcp.sh` rather than a bare `terraform destroy`, which removes only the GCP side and leaves the Neon project and the GitHub variables behind.

## Architecture

```
Google Cloud Project
├── Workload Identity Pool (GitHub OIDC)
│   └── Service Account (github-deployer)
├── Secret Manager (<system>-db; with sign-in also <system>-keycloak-admin-password, <system>-monolith-client-secret, <system>-monolith-session-secret)
├── Service Account (runtime, Cloud Run runtime identity)
├── Billing kill-switch (budget → Pub/Sub topic → Cloud Function, own service accounts)
└── IAM Roles
    ├── Cloud Run Admin
    ├── Secret Manager Accessor
    └── Service Account User
```

## Cost

Google Cloud bills **per resource, by usage**. Each service has its own meter (time, storage, requests, data transferred), and the charges add up on the billing account linked to the project. There is no flat fee. Many services have a monthly free tier, counted per billing account.

**In normal use the project costs $0**, and a **kill-switch** caps the worst case at about $5 a month plus a few cents. Strictly guaranteed $0 isn't possible on GCP: budget data lags usage by hours, so spending can run on a little before the kill-switch fires. The Docker Compose acceptance gates run on GitHub's runners and never touch GCP; they are the always-free path.

### What drives the cost

| Driver | When it happens | Why it stays at $0 |
|---|---|---|
| **Cloud Run** requests (vCPU-s, GiB-s, requests) | Only while a cloud stage runs tests or someone uses QA/production. Every cloud stage is manual (`workflow_dispatch`); the cloud acceptance cron is commented out, and QA/prod have none. | Request-based billing: an instance is billed only while it handles a request, and every service scales to zero (`--min-instances 0`). The free tier is 180,000 vCPU-s, 360,000 GiB-s and 2M requests a month. A cloud acceptance run keeps roughly 5–7 services (Keycloak, two stacks of system or backend+frontend, simulators, stubs) busy for the length of its suites, about 5,000–10,000 vCPU-s at 1 vCPU, so a few dozen runs a month fit. QA and production runs are only a deploy plus smoke tests. |
| **Network egress** | Responses leaving Google: pages and API responses to the test runners and browsers, and Cloud Run's queries to Neon (AWS us-east-2), which also leave Google. | The free allowance is about 1 GiB a month from North America. Database traffic is a few MB per run; UI suites loading the frontend bundle are the larger part. Past the allowance, egress costs about $0.12/GiB, i.e. cents. |
| **Image storage** | — | None: Cloud Run deploys the public GHCR images directly (`ghcr.io/<owner>/<repo>/...`, including the shared images), and Cloud Run imports an image once per deploy, not per instance. GitHub doesn't bill public package storage or pulls. The only Artifact Registry storage left is the kill-switch function's build image (a few MB, 0.5 GB free). |
| **Secret Manager** | Every deploy reads `<system>-db`. | 4 secret versions (6 free) and a few accesses per run (10,000 free). |
| **Cloud Logging** | Cloud Run request and container logs. | 50 GiB per project free. |
| **Kill-switch** (budget, Pub/Sub, Cloud Function) | A few budget notifications a day. | Budgets are free; Pub/Sub carries a few KB (10 GiB free); the function runs a few times a day (2M invocations free), and its source zip sits in a small Cloud Storage bucket (5 GB free). |
| **IAM, Workload Identity Federation, service accounts, enabled APIs, the project itself** | — | Free. |

Not on the GCP bill: **Neon Postgres** bills through the Neon account (free plan; see `neon.sh`), and **image builds** run in GitHub Actions, not Cloud Build. (The kill-switch function's one-off build does run in Cloud Build, within its free minutes.)

### Kill-switch

`billing-kill-switch.tf` creates a budget on this project at `billing_kill_switch_amount` (default 5, in the billing account's currency, so $5 for a USD account). Every budget update goes to a Pub/Sub topic, and the `billing-kill-switch` Cloud Function **unlinks the project from its billing account** as soon as the month's cost passes the budget. That stops everything billable in the project: Cloud Run services stop serving, and the cloud stages fail until billing is back.

- **First setup retries a 403**: on a brand-new project, Google refuses the function's Pub/Sub trigger with a 403 until the new project's permissions have propagated. `setup-gcp.sh` retries only that error (backoff up to 60 s, 20 minutes in all, then it fails naming the project); other errors are not retried.
- **To tell it fired**: `gcloud billing projects describe <project-id>` shows `billingEnabled: False`, gcloud and Terraform calls fail with `BILLING_DISABLED`, and the function's log says `Billing disabled for projects/<project-id>: cost X is over the budget Y`.
- **To restore billing**, re-run with a higher limit: raise `kill-switch-amount` in `cloud.yaml` and run `./setup-gcp.sh` (or, for one run, `BILLING_KILL_SWITCH_AMOUNT=10 ./setup-gcp.sh`; the next plain run sets `cloud.yaml`'s amount again). Before Terraform runs, the script (`kill-switch.sh`) raises the budget, links the billing account again and waits until billing is active. Terraform can't do this itself: with billing off, its plan fails reading Secret Manager and Cloud Storage. The limit must go up first because the budget still counts this month's cost, and the next notice (minutes away) would unlink billing again. Keeping the old limit asks for confirmation; it's fine once a new month has started.
- Google may delete resources of a project that stays without billing for a long time; `./setup-gcp.sh` recreates the GCP side.
- Keep the **budget alert** on the billing account (Billing > Budgets & alerts): one `$10 Monthly Budget Alert` budget, in USD like the billing account. It covers every project on the account and only alerts; the kill-switch budget above is separate and scoped to this project.

### Scale and limits

- **Scale to zero**: every service is deployed with `--min-instances 0` (for the system, backend and frontend services: `cloud-run.min-instances` in `cloud.yaml`, default 0). The trade-off is a cold start on the first request (Keycloak's is the slowest).
- **Small `max-instances`**: 1–2 per service, so a traffic spike or a runaway test can't fan out.

### Stages

Every flavor has manual QA and production stages (`<flavor>-{qa,prod}-stage.yml`, thin callers of `_qa-stage.yml` / `_prod-stage.yml`). Each has its own services and database, and with sign-in, shares the one Keycloak through its own QA or production realm (see `docker/keycloak/Dockerfile`). The production realm has no test client and no users, so add real users in the Keycloak admin console.

### What would start costing money

- Uncommenting the cloud acceptance cron (`<flavor>-acceptance-stage.yml`): hourly runs would use up the Cloud Run free tier within days, and the kill-switch would then stop the project.
- Setting `min-instances ≥ 1` on any service, or switching a service to instance-based ("CPU always allocated") billing: one always-on instance costs a few dollars a month or more.
- Heavy system-test traffic or large responses going past the egress or logging free tiers.
- More secret versions than the free 6.

Prices and free tiers change. Check the [Cloud Run pricing page](https://cloud.google.com/run/pricing) and the project's **Billing → Reports** for current figures.

## Extension points

A system made from shop re-syncs these setup files from shop (greeter: `scripts/sync-cloud-setup-from-shop.sh`), which overwrites local edits. Put the system's own additions in the files below instead: shop never ships them, and the sync keeps them.

### System-local Terraform

Put the system's own resources in `terraform/*.local.tf` files (e.g. `terraform/redis.local.tf`). Terraform loads every `.tf` file in `terraform/`, so they are planned and applied by `./setup-gcp.sh` and destroyed by `./teardown-gcp.sh` with the rest, in the same state. They can use shop's resources and locals, e.g. `google_project.this.project_id`, `var.region`, `local.system_name`, `google_service_account.runtime.email`. Shop never ships a `*.local.tf` file, and the sync keeps them. Commit them in the system's repo.

```hcl
# terraform/events.local.tf
resource "google_pubsub_topic" "events" {
  project = google_project.this.project_id
  name    = "${local.system_name}-events"

  depends_on = [google_project_service.required_apis]
}
```

### Extra runtime secrets

Shop's runtime secrets (`<system>-db` and, with sign-in, the Keycloak ones) come from a fixed list in `terraform/main.tf`. Declare the system's own secrets in a `terraform/*.local.tf` file the same way: the secret, and an accessor grant for the runtime service account (`runtime@<project>.iam.gserviceaccount.com`, which every Cloud Run service runs as). Terraform then creates and grants them with the rest, and `./teardown-gcp.sh` deletes them with the project. The values never go in git or in the Terraform state: add them out of band, like shop does for `<system>-db`.

```hcl
# terraform/secrets.local.tf
resource "google_secret_manager_secret" "local_runtime" {
  for_each  = toset(["${local.system_name}-redis-password"])
  project   = google_project.this.project_id
  secret_id = each.value

  replication {
    auto {}
  }

  depends_on = [google_project_service.required_apis]
}

resource "google_secret_manager_secret_iam_member" "local_runtime_accessor" {
  for_each  = google_secret_manager_secret.local_runtime
  project   = google_project.this.project_id
  secret_id = each.value.secret_id
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.runtime.email}"
}
```

Set the value once, by hand (`printf '%s' "$VALUE" | gcloud secrets versions add <system>-redis-password --data-file=- --project <project>`) or from a `setup-gcp.local.sh` hook (below; it runs after Terraform has created the secret) that adds a version only when `gcloud secrets versions list` shows none, so a re-run keeps it. Add it before the first deploy that reads it: a Cloud Run service whose secret has no version does not start. A service reads it with `--set-secrets REDIS_PASSWORD=<system>-redis-password:latest` and `--service-account runtime@<project>.iam.gserviceaccount.com` in its `gcloud run deploy` (e.g. in the `local-deploy` action below).

### Setup and teardown hooks

- `setup-gcp.local.sh`, in the repo root (next to `setup-gcp.sh`, or in `CLOUD_REPO_ROOT`): runs after the core steps (Terraform, Neon, secrets, custom domains, GitHub secrets check), before the summary.
- `teardown-gcp.local.sh`, in the repo root (next to `teardown-gcp.sh`, or in `CLOUD_REPO_ROOT`): runs after the confirmation and before the core steps, while the GCP project still exists, so it can remove what the system added.

Both run with `bash` (no executable bit needed) from the repo root, and get `PROJECT_ID`, `SYSTEM` and `REPO` in the environment (setup also `REGION`; in teardown `PROJECT_ID` is empty when the state holds no project). A hook that fails stops the script: setup before its summary, teardown before anything is deleted. A setup that is cancelled at the plan confirmation exits before the hook.

```bash
# setup-gcp.local.sh
set -euo pipefail
# Idempotent: setup-gcp.sh is re-run often
topics=$(gcloud pubsub topics list --project "$PROJECT_ID" --format="value(name)")   # a failed list stops the hook
if ! grep -qx "projects/$PROJECT_ID/topics/$SYSTEM-events" <<< "$topics"; then
  gcloud pubsub topics create "$SYSTEM-events" --project "$PROJECT_ID"
fi
```

### Extra service per environment

To deploy an extra service (a worker, an API next to the shop) to every environment, add a local composite action at `.github/actions/local-deploy/action.yml`. Shop never ships it. The stage workflows `_acceptance-stage.yml` (acceptance) and `_deploy-stage.yml` (QA and production) run it as the last step of their `deploy-stack` job, after the system and its external systems are deployed and healthy, before the smoke and acceptance tests run. Without the file the step is skipped and nothing changes.

Inputs the action receives:

| Input | Value |
|-------|-------|
| `stage` | `acceptance`, `qa` or `production` |
| `environment` | the GitHub Environment the job runs in, e.g. `multitier-java-qa` |
| `project-id` | `GCP_PROJECT_ID` of that environment |
| `region` | `GCP_REGION` of that environment |
| `system-name` | `SYSTEM_NAME` |
| `architecture` | `multitier` or `monolith` |
| `language` | `java`, `dotnet` or `typescript` |
| `stack` | `real` or `stub`, in acceptance only (empty otherwise) |

Declare the inputs the action uses. Acceptance deploys two stacks per run (`real` and `stub`, in parallel), so the action runs twice there: include `stack` in the service name, or the two runs overwrite each other.

The action authenticates nothing itself: the job's Google Cloud auth and `gcloud` setup steps have already run, so `gcloud` is logged in as the deployer service account. That account can deploy Cloud Run services in the project; anything beyond that (other APIs, roles) comes from your own `*.local.tf` files. A failing step fails the job, and so the stage.

```yaml
# .github/actions/local-deploy/action.yml
name: local-deploy
description: Deploy the extra service
inputs:
  stage: { required: true }
  project-id: { required: true }
  region: { required: true }
  system-name: { required: true }
  stack: { required: false, default: '' }
runs:
  using: composite
  steps:
    - shell: bash
      run: |
        set -euo pipefail
        gcloud run deploy "${{ inputs.system-name }}-extra-${{ inputs.stage }}${{ inputs.stack && format('-{0}', inputs.stack) || '' }}" \
          --project "${{ inputs.project-id }}" --region "${{ inputs.region }}" \
          --image ghcr.io/my-org/my-extra:latest --allow-unauthenticated
```

Greeter's sync (`scripts/sync-cloud-setup-from-shop.sh` in optivem/greeter) does not sync `.github/`, so the action is kept. If a system syncs the workflows later, keep `.github/actions/local-deploy/`.

## Troubleshooting

### Authentication issues
```bash
# Re-authenticate to Google Cloud
gcloud auth login

# Verify authentication
gcloud auth list
```

### Having to `gcloud auth login` every day

**Symptom:** `gcloud` (and so `./setup-gcp.sh` and `./teardown-gcp.sh`) fails with `There was a problem refreshing your current auth tokens: Reauthentication failed`, even though `gcloud auth list` still shows your account. The devcontainer keeps gcloud's credentials on a docker volume, so they survive rebuilds; what expires is the session.

**Cause:** on Google Workspace / Cloud Identity accounts, Google applies a default **16-hour session length** to the Cloud SDK and Cloud Console. It is enforced through Access Context Manager, not the Admin console, so setting **Security → Google Cloud session control → Never require reauthentication** in the Admin console does **not** lift it for `gcloud` (that page is labelled "excluding Cloud SDK").

**Fix (once, as a Workspace admin):**

1. In the Admin console, **Directory → Groups → Create group**, e.g. `gcloud-no-reauth@<your-domain>`. Add the **Security** label, use a restricted access type (not Public, or anyone could join and opt out of reauthentication), set "Who can join" to invited users only, and add yourself as the only member.
2. Copy the group ID from the browser URL: `admin.google.com/ac/groups/<GROUP_ID>/members`. (`gcloud identity groups describe` needs the Cloud Identity API enabled on a quota project; the URL avoids that.)
3. Get the organization ID with `gcloud organizations list`, then create the binding:
   ```bash
   cat > /tmp/binding.yaml <<'EOF'
   scopedAccessSettings:
   - scope: {clientScope: {restrictedClientApplication: {name: Google Cloud SDK}}}
     activeSettings: {sessionSettings: {sessionLength: 0s, sessionReauthMethod: LOGIN, sessionLengthEnabled: false}}
   - scope: {clientScope: {restrictedClientApplication: {name: Cloud Console}}}
     activeSettings: {sessionSettings: {sessionLength: 0s, sessionReauthMethod: LOGIN, sessionLengthEnabled: false}}
   EOF
   gcloud access-context-manager cloud-bindings create \
     --organization=<ORG_ID> --group-key=<GROUP_ID> \
     --binding-file=/tmp/binding.yaml
   ```
   For a daily login instead of none, use `sessionLength: 86400s` and `sessionLengthEnabled: true` in both blocks.
4. Run `gcloud auth login --no-launch-browser` once more; only new sessions pick up the binding.

**Check it:** `gcloud access-context-manager cloud-bindings list --organization=<ORG_ID>` lists the binding. If `gcloud auth print-access-token` still works more than 16 hours after the login, the fix holds.

**Trade-off:** with reauthentication off, a leaked gcloud refresh token stays valid until revoked (`gcloud auth revoke`, or the user's security page). Keep the group to the people who need it. Source: [Session controls for reauthentication](https://docs.cloud.google.com/access-context-manager/docs/session-controls-for-reauthentication).

### Billing account not found
```bash
# List all billing accounts
gcloud billing accounts list
```

If none is listed, set one up at <https://console.cloud.google.com/billing> and re-run `./setup-gcp.sh`.

### State corruption
If Terraform state gets corrupted, refresh:
```bash
terraform refresh
```

Or restore an earlier state: the bucket is versioned, so `gcloud storage ls -a gs://<state-project>-tfstate/<owner>/<repo>/` lists previous versions to copy back. Don't delete the remote state to "start fresh" — Terraform would then create a second project.

## See Also

- [Terraform Google Provider](https://registry.terraform.io/providers/hashicorp/google/latest/docs)
- [GCP IAM Roles](https://cloud.google.com/iam/docs/understanding-roles)
- [Workload Identity Federation](https://cloud.google.com/docs/authentication/workload-identity-federation)

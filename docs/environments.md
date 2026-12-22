# Environments

Every cloud environment runs on Cloud Run in the project that `gh optivem cloud setup` creates. Each is a set of
permanent services with stable names. A run deploys a new revision of the same services and never deletes
them, so an environment's URLs stay the same between runs. Services scale to zero (min-instances 0): an
environment that has been idle answers its first request after a cold start, and costs nothing while idle.

| Environment | Used by | Stack | Reference-variant URL (multitier-typescript) |
|---|---|---|---|
| Acceptance | acceptance suites in the cloud acceptance stage | `stub`: system + stubs | `https://shop-acc.optivem.com` (custom domain, opt-in) |
| E2E | e2e suites in the cloud acceptance stage | `real`: system + simulators | `https://shop-e2e.optivem.com` (custom domain, opt-in) |
| QA | QA stage and QA sign-off | system + simulators | `https://shop-qa.optivem.com` (custom domain, opt-in) |
| Production | production stage | system + simulators | `https://shop.optivem.com` (custom domain, opt-in) |

**No production approval.** No path to production asks a person to approve the deployment, on purpose (continuous
deployment). A meta release (`meta-release-stage`), a production stage started by hand and a
[quick deploy](#quick-deploy) all deploy on their own. The gates of a meta release are the acceptance pipeline and
the QA sign-off (`qa/signoff`); a run started by hand is already a deliberate act.

**Clock.** Only the `stub` stacks (Acceptance, and the local and pipeline `stub` compose stacks) read "now" from
the external clock stub, so tests can set the date. Every other stack runs `EXTERNAL_SYSTEM_MODE=real`, where each
backend reads its local system clock. Production must: under the prod profile every backend refuses to start with
`EXTERNAL_SYSTEM_MODE` set to anything but `real`.

Service names, with `<system>` from the `SYSTEM_NAME` repo variable and `<flavor>` as `<architecture>-<language>`:

| Environment | Monolith | Multitier |
|---|---|---|
| Acceptance | `<system>-<flavor>-stub` | `<system>-<flavor>-stub-frontend`, `-stub-backend` |
| E2E | `<system>-<flavor>-real` | `<system>-<flavor>-real-frontend`, `-real-backend` |
| QA | `<system>-<flavor>-qa` | `<system>-<flavor>-qa-frontend`, `-qa-backend` |
| Production | `<system>-<flavor>-production` | `<system>-<flavor>-production-frontend`, `-production-backend` |

Each has the `run.app` URL `https://<service>-<project-number>.<region>.run.app`. All of them share one
Keycloak (`<system>-keycloak`), with a realm per stage. Its database shares one Postgres compute with
the shop databases, so `deploy-keycloak` caps Keycloak at 20 database connections (`KC_DB_POOL_MAX_SIZE`)
to keep parallel acceptance runs from running that compute out of memory.

## Quick deploy

`quick-deploy-multitier-typescript.yml` puts a change on the reference variant's **real production**
(`https://shop.optivem.com`) in minutes, for checking small UI changes live without going through commit,
acceptance, QA and prod:

```bash
gh workflow run quick-deploy-multitier-typescript.yml -f ref=main
```

It builds `multitier-backend-typescript` and `multitier-frontend-react` from `ref`, tagged `quick-<sha>`,
runs the DB migrations from that commit, and swaps the image of the existing production backend and
frontend (`gcloud run services update`, so they keep their settings). Their dependencies come along: the
simulators (ERP, tax, clock) and the shared Keycloak are built from that commit and deployed too. A
production must already exist (one regular prod-stage run).

- **Only what changed.** It compares `ref` with what production serves now and builds and deploys only the
  parts that changed: the frontend if `system/multitier/frontend-react` changed, the backend if
  `system/multitier/backend-typescript` changed, the migrations if `system/db` changed, the simulators if
  `external-systems` changed (ERP data and product photos included), Keycloak if `docker/keycloak` changed.
  A UI-only change is frontend only. Anything it cannot determine is deployed; `-f deploy-all=true` forces
  all of them. Keycloak is shared by every variant and stage, as in any prod stage; it restarts only when
  its image changed.
- **Untested.** No test of any kind runs: no commit-stage, acceptance, QA or smoke suite.
- **No release.** It never touches `VERSION`, release or RC tags, RC images or GitHub releases.
- **Refuses during a release.** It fails ("a release is in progress, try later") while any
  `multitier-typescript-prod-stage.yml` run is queued or running, and its deploy job shares that stage's
  concurrency group, so it never races or replaces a prod-stage run.
- **Temporary.** The next regular prod release overwrites it. If that release fails, its rollback
  restores the revisions that served before it, which is then the quick-deploy revision.

## GKE (opt-in)

Cloud Run is the default target for every environment, and nothing on this page changes unless you opt in.
GKE (Google Kubernetes Engine) is an opt-in alternative for running the system from the Helm chart (first
stage: `monolith-java`), for learning Kubernetes deployment. It is off by default: no pipeline, workflow
input or schedule creates a GKE cluster unless you turn it on yourself.

Cost: unlike Cloud Run, which scales to zero and costs nothing while idle, a GKE cluster bills for its nodes
(and the cluster management fee, depending on the mode) for as long as it exists, idle or not. Create it only
when you need it and delete it when you are done. The default pipeline stays on Cloud Run, stays green and
costs $0 while idle. The acceptance stage's Kubernetes option runs on a local kind cluster instead, which
also costs $0.

## Custom domains

Only the reference variant (multitier-typescript) gets custom domains. Only its frontend is mapped; the
backend stays on `run.app`, and the frontend proxies `/api` to it. The other five flavors, and repos
scaffolded from this one, stay on `run.app` until you opt in. The one exception is Keycloak, which has
its own domain for every flavor: one per GCP project (see [Keycloak](#keycloak) below).

The domains are opt-in through five repo variables, which `gh optivem cloud domains` sets:

| Variable | Example | Maps |
|---|---|---|
| `ACC_DOMAIN` | `shop-acc.optivem.com` | `<system>-multitier-typescript-stub-frontend` |
| `E2E_DOMAIN` | `shop-e2e.optivem.com` | `<system>-multitier-typescript-real-frontend` |
| `QA_DOMAIN` | `shop-qa.optivem.com` | `<system>-multitier-typescript-qa-frontend` |
| `PROD_DOMAIN` | `shop.optivem.com` | `<system>-multitier-typescript-production-frontend` |
| `KEYCLOAK_DOMAIN` | `shop-auth.optivem.com` | `<system>-keycloak` (all flavors; the repo variable for qa and production, a GitHub Environment variable for an environment in its own project; see [Keycloak](#keycloak)) |

If a variable is set, the stage workflow passes it on: `multitier-typescript-acceptance-stage.yml` (acc, E2E) to
`_acceptance-stage.yml`, and `multitier-typescript-qa-stage.yml` / `multitier-typescript-prod-stage.yml` (QA, production)
through `_qa-stage.yml` / `_prod-stage.yml` to `_deploy-stage.yml`. That stage:

- adds the domain to the backend's `ALLOWED_ORIGINS` and, through the Keycloak admin API, to the
  `shop-frontend` client's redirect URIs, post-logout redirect URIs and web origins (add-only, in the
  stage's realm: `shop`, `shop-qa` or `shop-prod`),
- waits for `https://<domain>/` after the deploy, which checks TLS and the mapping,
- points the UI tests (acceptance) or smoke tests (QA, production) at `https://<domain>`.

If a variable is unset, the stage behaves exactly as it did before: everything stays on `run.app`.

### Keycloak

`KEYCLOAK_DOMAIN` belongs to the Keycloak of a GCP project, which every flavor and stage in that project
shares, so `_acceptance-stage.yml` and `_deploy-stage.yml` read it directly (no caller passes it). When it is set:

- `deploy-keycloak` sets Keycloak's public hostname (`KC_HOSTNAME`) to `https://<domain>`, so every realm
  (`shop`, `shop-qa`, `shop-prod`) issues tokens with `iss` = `https://<domain>/realms/<realm>` and serves
  its login pages there, and waits for the realm's discovery document on the domain,
- every backend gets `AUTH_ISSUER_URI` / `AUTH_JWK_SET_URI` (and the monolith `AUTH_TOKEN_URI`) on the
  domain, every multitier frontend `KEYCLOAK_URL`, and the acceptance harness `KEYCLOAK_URL[_REAL|_STUB]`,
- the admin API calls in `deploy-keycloak` (shop-prod client reconcile, frontend origins) stay on
  `run.app`, so they work whether or not the mapping serves yet.

Unset, Keycloak's hostname and every URL stay on `run.app`, exactly as before.

**Cutover.** Setting the variable changes the token issuer on the next Keycloak deploy, which is one
coordinated switch with a known cost: existing sessions and tokens stop working, so users log in again
once, and every backend not yet redeployed rejects the new tokens until it is. Redeploy the acceptance
stage of all six flavors and the QA stages straight away; a production deploy picks up the new issuer
with its next release (until then, login on that flavor's production fails). Deleting the variable
switches back the same way.

### Per-environment auth domain

Each environment owns its frontend, its Keycloak and both domains. A Keycloak, and so its domain mapping,
lives in one GCP project, so an environment in its own project (`gh optivem cloud setup --env <env>`) signs in on a
Keycloak domain of its own:

| Environment | Project | Keycloak domain |
|---|---|---|
| acceptance (with e2e, the acceptance stage's real stack) | its own (`shop-1a37fd`) | `shop-acc-auth.optivem.com` (`environments.acceptance.auth-domain`) |
| qa, production | the main project (`shop-90b6e2`) | `shop-auth.optivem.com` (`auth.domain`) |

In `cloud.yaml`, `environments.<env>.auth-domain` sets an environment's Keycloak domain (not for `e2e`);
without it the environment uses `auth.domain` (see [Cloud settings](https://github.com/optivem/gh-optivem/blob/main/internal/scaffolding/cloudsetup/bundle/terraform/README.md#cloud-settings-cloudyaml)). `gh optivem cloud setup
--env <env>` maps that domain to the project's `<system>-keycloak` and sets `KEYCLOAK_DOMAIN` on each of the
environment's GitHub Environments (for acceptance: `acceptance` and `<architecture>-<language>-acceptance`),
not the repo variable, which stays `shop-auth.optivem.com` for qa and production. `_acceptance-stage.yml`
reads `KEYCLOAK_DOMAIN` in the jobs that run in the `<architecture>-<language>-acceptance` GitHub Environment,
so that environment's value wins over the repo variable. `ACC_DOMAIN` and `E2E_DOMAIN` stay repo variables;
only their mappings move. When qa or production move to their own project, they get their own `<env>-auth`
domain the same way.

**Until the domains are mapped** (e.g. the CNAME cannot be added yet): set `KEYCLOAK_DOMAIN=none` on the acceptance
GitHub Environments and delete the `ACC_DOMAIN` and `E2E_DOMAIN` repo variables: the acceptance stage then signs
in on its own project's Keycloak on run.app. `gh optivem cloud setup --env acceptance` sets all three once the mappings are ready.

**Moving acceptance to its own project** (one time, by the domain owner):

1. **DNS.** Add a CNAME `shop-acc-auth.optivem.com` -> `ghs.googlehosted.com` (`shop-acc` and `shop-e2e`
   keep their CNAMEs).
2. **Free the frontend domains.** A domain maps in one project only, so delete the acceptance mappings in
   the main project (they stop serving until the new certificates are issued):

   ```bash
   gcloud beta run domain-mappings delete --domain shop-acc.optivem.com --region us-central1 --project shop-90b6e2
   gcloud beta run domain-mappings delete --domain shop-e2e.optivem.com --region us-central1 --project shop-90b6e2
   ```

   Keep `shop-auth.optivem.com` there: qa and production sign in on it.
3. **Map and set the variables.** Run `gh optivem cloud setup --env acceptance`, which maps `shop-acc`, `shop-e2e` and
   `shop-acc-auth` in the acceptance project and sets `KEYCLOAK_DOMAIN=shop-acc-auth.optivem.com` on the
   acceptance GitHub Environments. Or run only the mapping step:

   ```bash
   PROJECT_ID=shop-1a37fd REGION=us-central1 SYSTEM=shop \
   ACC_DOMAIN=shop-acc.optivem.com E2E_DOMAIN=shop-e2e.optivem.com \
   KEYCLOAK_DOMAIN=shop-acc-auth.optivem.com \
   GH_ENVS=$'acceptance\nmultitier-java-acceptance\nmultitier-dotnet-acceptance\nmultitier-typescript-acceptance\nmonolith-java-acceptance\nmonolith-dotnet-acceptance\nmonolith-typescript-acceptance' \
   gh optivem cloud domains
   ```

   A domain still mapped in the main project stops the script with the delete command for it. Re-run it
   until every domain reports ready (15 to 60 minutes after the CNAME resolves).
4. **Re-run the acceptance stages** of all six flavors: their Keycloak deploy switches the acceptance
   Keycloak's issuer to `https://shop-acc-auth.optivem.com`, and their UI tests sign in on it.

### One-time setup (domain owner)

The workflow doesn't create the mapping, because Cloud Run only maps a domain for a verified owner of
it, and the CI deployer service account isn't one. You create the mapping once with your own gcloud
account, and it stays in place across redeploys.

1. **Verify the domain.** In [Search Console](https://search.google.com/search-console), verify the parent
   domain (e.g. `optivem.com`) for the Google account that gcloud uses (a TXT record at your DNS provider).
   Check it with `gcloud domains list-user-verified --project=<project>`.
2. **Add the DNS records.** Add a CNAME for each subdomain, pointing to `ghs.googlehosted.com`
   (e.g. `shop-acc`, `shop-e2e`, `shop-qa`, `shop` and `shop-auth` for Keycloak).
3. **Deploy once.** Run the acceptance, QA and production stages of multitier-typescript once, so the services to map exist.
4. **Map and set the variables:**

   ```bash
   ACC_DOMAIN=shop-acc.optivem.com E2E_DOMAIN=shop-e2e.optivem.com \
   QA_DOMAIN=shop-qa.optivem.com PROD_DOMAIN=shop.optivem.com \
   KEYCLOAK_DOMAIN=shop-auth.optivem.com gh optivem cloud domains
   ```

   The script creates the domain mappings (it needs the gcloud `beta` component). It sets each
   variable only once that domain's mapping is ready and its certificate is issued, usually 15 to 60
   minutes after the CNAME resolves. Re-run the script until it reports all of them as ready. `gh optivem cloud setup`
   runs it too with the domains in `cloud.yaml` (each environment's `domain`, and `auth.domain` for Keycloak;
   see [Cloud settings](https://github.com/optivem/gh-optivem/blob/main/internal/scaffolding/cloudsetup/bundle/terraform/README.md#cloud-settings-cloudyaml)), so you can put them there instead and re-run `gh optivem cloud setup`.

To opt out, delete the variables (e.g. `gh variable delete QA_DOMAIN`).
The mappings can stay; the `run.app` URLs keep working. `gh optivem cloud teardown` removes the variables, and
the mappings go with the project.

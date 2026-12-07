#!/usr/bin/env bash
set -euo pipefail

# Setup Google Cloud infrastructure using Terraform
# Prerequisite: gcloud, gh and neonctl authenticated, and a GCP billing account
# Optional: SYSTEM_NAME=<4-14 chars> overrides the name derived from the repo (prefixes the GCP project, services, secrets, databases).
#   Keep it to 8 chars or fewer to deploy multitier-typescript to production (12 for multitier-dotnet): Cloud Run caps service names at 49.
# Optional: BILLING_KILL_SWITCH_AMOUNT=<whole number, default 5> sets the monthly cost at which billing is unlinked (terraform/billing-kill-switch.tf);
#   after the kill-switch has fired, re-run with a higher amount: the script raises the limit and links billing again before Terraform runs
# Optional: KEYCLOAK=true|false: whether the system has sign-in (Keycloak). Default: detected, true when
#   docker/keycloak/Dockerfile exists. false skips the Keycloak database, secrets and GitHub secret.
# Optional: KC_ADMIN_PASSWORD=<password> sets the Keycloak admin password on first setup (default: generated)
# Optional: FLAVORS="<architecture>-<language> ..." creates the Neon databases of only these flavors (space or comma
#   separated; architecture monolith|multitier, language java|dotnet|typescript), e.g. FLAVORS=multitier-java.
#   Default: all six. Re-running with more flavors adds the missing databases; it never deletes any.
# Optional: ACC_DOMAIN / E2E_DOMAIN / QA_DOMAIN / PROD_DOMAIN=<domain> map the permanent environments, and
#   KEYCLOAK_DOMAIN=<domain> the shared Keycloak, to custom domains: this script then runs setup-custom-domains.sh,
#   whose header lists what you need first (domain verified for your gcloud account, a CNAME to ghs.googlehosted.com)
# Usage: ./setup-gcp.sh [--yes] [--env <name>]
#   --yes applies Terraform plans that change/destroy resources without asking.
#   --env <name> (lowercase, [a-z][a-z0-9-]{0,19}) sets up that environment on its own: its own GCP project, Terraform
#   state (prefix <owner/repo>/<name>) and GitHub Environment variables (GCP_PROJECT_ID, GCP_REGION,
#   GCP_WORKLOAD_IDENTITY_PROVIDER, GCP_SERVICE_ACCOUNT) on every GitHub Environment of the stage:
#     acceptance: acceptance, <architecture>-<language>-acceptance     qa: qa, <architecture>-<language>-qa
#     production: production, production-release, <architecture>-<language>-production
#     any other name: a GitHub Environment of that name
#   Without --env: one project for the whole system, state prefix <owner/repo>, repo-level variables.

# shellcheck source=terraform/state-backend.sh
source "$(dirname "$0")/terraform/state-backend.sh"
parse_script_args true "$@" || exit 1
[[ -z "$ENVIRONMENT" ]] || validate_environment_name "$ENVIRONMENT" || exit 1

# Flavors whose databases to create (see FLAVORS above). Checked before anything is created.
DEFAULT_FLAVORS="multitier-java multitier-dotnet multitier-typescript monolith-java monolith-dotnet monolith-typescript"
flavors_list="${FLAVORS:-$DEFAULT_FLAVORS}"
read -r -a SELECTED_FLAVORS <<< "${flavors_list//,/ }"
for flavor in "${SELECTED_FLAVORS[@]}"; do
  case "$flavor" in
    multitier-java|multitier-dotnet|multitier-typescript|monolith-java|monolith-dotnet|monolith-typescript) ;;
    *) echo "❌ Unknown flavor '$flavor' in FLAVORS (expected <monolith|multitier>-<java|dotnet|typescript>)." >&2; exit 1 ;;
  esac
done
(( ${#SELECTED_FLAVORS[@]} > 0 )) || { echo "❌ FLAVORS names no flavor." >&2; exit 1; }

# Sign-in (see KEYCLOAK above): detected from the Keycloak image's build context unless set
if [[ -z "${KEYCLOAK:-}" ]]; then
  if [[ -f "$(dirname "$0")/docker/keycloak/Dockerfile" ]]; then KEYCLOAK=true; else KEYCLOAK=false; fi
fi
case "$KEYCLOAK" in
  true|false) ;;
  *) echo "❌ KEYCLOAK must be true or false, not '$KEYCLOAK'." >&2; exit 1 ;;
esac
if [[ "$KEYCLOAK" == false && -n "${KEYCLOAK_DOMAIN:-}" ]]; then
  echo "❌ KEYCLOAK_DOMAIN is set, but the system has no Keycloak (KEYCLOAK=false): unset KEYCLOAK_DOMAIN, or set KEYCLOAK=true." >&2
  exit 1
fi

# Mirror everything (stdout and stderr, prompts included) to a log file, so a run can be followed
# or reviewed later (newest: ls -t .tmp/logs/setup-gcp-*.log | head -1); .tmp/ is gitignored.
LOG_DIR="$(cd "$(dirname "$0")" && pwd)/.tmp/logs"
mkdir -p "$LOG_DIR"
LOG_FILE="$LOG_DIR/setup-gcp-$(date -u +%Y%m%dT%H%M%SZ).log"
exec > >(tee -a "$LOG_FILE") 2>&1
echo "Log: $LOG_FILE"

echo "========================================="
echo " GCP Infrastructure Setup (Terraform)"
echo "========================================="
echo ""

# shellcheck source=terraform/neon.sh
source "$(dirname "$0")/terraform/neon.sh"
# shellcheck source=terraform/kill-switch.sh
source "$(dirname "$0")/terraform/kill-switch.sh"

# Check prerequisites
echo "Checking prerequisites..."
PREREQ_OK=true

"$(dirname "$0")/check-prereqs.sh" --cloud || PREREQ_OK=false

GCP_ACCOUNT=$(gcloud auth list --filter=status:ACTIVE --format="value(account)" 2> /dev/null | head -1) || GCP_ACCOUNT=""
[[ -n "$GCP_ACCOUNT" ]] && echo "  ✅ Google Cloud account: $GCP_ACCOUNT"

neon_check_auth || PREREQ_OK=false

# Terraform's google provider prefers Application Default Credentials; without them, hand it a token from
# the 'gcloud auth login' session (valid ~1h, enough for one apply). Avoids the separate ADC login, which
# org policies or the consent screen's per-scope checkboxes can block.
if [[ -n "${GCP_ACCOUNT:-}" ]]; then
  if gcloud auth application-default print-access-token &> /dev/null; then
    echo "  ✅ Terraform credentials: Application Default Credentials"
  elif GOOGLE_OAUTH_ACCESS_TOKEN=$(gcloud auth print-access-token 2> /dev/null); then
    export GOOGLE_OAUTH_ACCESS_TOKEN
    echo "  ✅ Terraform credentials: gcloud session token ($GCP_ACCOUNT)"
  else
    echo "❌ Could not get an access token for Terraform. Run: gcloud auth login --no-launch-browser"
    PREREQ_OK=false
  fi
fi

if [[ "$PREREQ_OK" != "true" ]]; then
  echo ""
  echo "❌ Prerequisites not met. Please fix above and try again."
  exit 1
fi

echo ""

# Get GitHub repo
REPO=$(gh repo view --json nameWithOwner -q '.nameWithOwner')
echo "  📦 GitHub repo: $REPO"
echo "  🔑 Keycloak (sign-in): $KEYCLOAK"
STATE_PREFIX="$REPO${ENVIRONMENT:+/$ENVIRONMENT}"   # one Terraform state per environment
[[ -z "$ENVIRONMENT" ]] || echo "  🌍 Environment: $ENVIRONMENT (state prefix $STATE_PREFIX)"
echo ""

# The state project comes first: the billing lookup below needs a project to run against
echo "Checking Terraform state project..."
STATE_PROJECT=$(ensure_state_project)
echo "  ✅ State project: $STATE_PROJECT"
echo ""

# Get or prompt for billing account
echo "Checking GCP billing account..."
BILLING_ACCOUNT=$(gcloud billing accounts list --billing-project="$STATE_PROJECT" --format="value(name)" --limit=1) || {
  rc=$?
  echo "❌ 'gcloud billing accounts list' failed (exit $rc) — see stderr above" >&2
  exit "$rc"
}

if [[ -z "$BILLING_ACCOUNT" ]]; then
  echo "❌ No active billing account found."
  echo "   Set up billing at: https://console.cloud.google.com/billing"
  echo "   Then re-run this script."
  exit 1
fi

echo "  ✅ Billing account: $BILLING_ACCOUNT"
echo ""

# Before Terraform: with billing unlinked, its plan can't even read the project's resources
echo "Checking the billing kill-switch..."
restore_billing_if_killed "$BILLING_ACCOUNT" "$STATE_PROJECT" "${BILLING_KILL_SWITCH_AMOUNT:-5}" "$AUTO_APPROVE"
echo ""

# Initialize Terraform
echo "Initializing Terraform (remote state in GCS)..."
cd "$(dirname "$0")/terraform"
STATE_BUCKET=$(ensure_state_backend "$STATE_PROJECT" "$BILLING_ACCOUNT")
echo "  ✅ State: gs://$STATE_BUCKET/$STATE_PREFIX"
use_state_project_for_quota "$STATE_PROJECT"
init_state_backend "$STATE_BUCKET" "$STATE_PREFIX"

# Plan
echo ""
echo "Planning infrastructure..."
terraform plan -var="github_repo=$REPO" -var="billing_account_id=$BILLING_ACCOUNT" -var="system_name=${SYSTEM_NAME:-}" -var="keycloak=$KEYCLOAK" -var="environment=$ENVIRONMENT" \
  -var="billing_kill_switch_amount=${BILLING_KILL_SWITCH_AMOUNT:-5}" -out=tfplan

# Apply: additions go ahead; updates/deletes need confirmation (or --yes)
plan_json=$(terraform show -json tfplan)
RISKY=$(jq -r '.resource_changes[]? | select(.change.actions | index("update") or index("delete")) | "    \(.change.actions | join("/")): \(.address)"' <<< "$plan_json")
CREATES=$(jq '[.resource_changes[]? | select(.change.actions == ["create"])] | length' <<< "$plan_json")

if [[ -z "$RISKY" && "$CREATES" -eq 0 ]]; then
  echo ""
  echo "  ✅ Infrastructure already up to date"
elif [[ -n "$RISKY" && "$AUTO_APPROVE" != "true" ]]; then
  echo ""
  echo "⚠️  This plan CHANGES or DELETES existing resources:"
  echo "$RISKY"
  echo "Proceed with applying? (yes/no)"
  read -r PROCEED
  if [[ "$PROCEED" != "yes" ]]; then
    echo "Cancelled. Run './setup-gcp.sh${ENVIRONMENT:+ --env $ENVIRONMENT}' again to continue."
    rm -f tfplan
    exit 0
  fi
fi

if [[ -n "$RISKY" || "$CREATES" -gt 0 ]]; then
  echo ""
  echo "Applying infrastructure ($CREATES to add${RISKY:+, plus the changes above})..."
  terraform apply tfplan
fi
rm -f tfplan

# Get outputs
echo ""
echo "✅ Infrastructure ready"
echo ""
echo "Retrieving outputs..."
PROJECT_ID=$(terraform output -raw project_id)
REGION=$(terraform output -raw region)
WIF_PROVIDER=$(terraform output -raw workload_identity_provider)
SA_EMAIL=$(terraform output -raw service_account_email)
SYSTEM=$(terraform output -raw system_name)
DB_PREFIX="${SYSTEM//-/_}"   # Postgres identifiers can't hold the hyphen: my-app -> my_app

# The project exists now, so Application Default Credentials can use it as their quota project
set_adc_quota_project "$PROJECT_ID"

# Configure GitHub repo with variables
echo ""
echo "Configuring GitHub repository..."
if [[ -z "$ENVIRONMENT" ]]; then
  gh variable set GCP_PROJECT_ID --body "$PROJECT_ID"
  gh variable set GCP_REGION --body "$REGION"
  gh variable set GCP_WORKLOAD_IDENTITY_PROVIDER --body "$WIF_PROVIDER"
  gh variable set GCP_SERVICE_ACCOUNT --body "$SA_EMAIL"
else
  # The environment's own project: variables go on each GitHub Environment of the stage (created when missing)
  GH_ENVS=$(github_environments_for "$ENVIRONMENT" "${SELECTED_FLAVORS[@]}")   # a failure stops here (set -e)
  while IFS= read -r gh_env; do
    # Create only a missing environment: a PUT without a body would reset an existing one's protection rules
    if ! env_err=$(gh api "repos/$REPO/environments/$gh_env" 2>&1 > /dev/null); then
      if [[ "$env_err" == *"HTTP 404"* ]]; then
        gh api -X PUT "repos/$REPO/environments/$gh_env" > /dev/null
        echo "  ✅ Created GitHub Environment $gh_env"
      else
        echo "❌ Could not read GitHub Environment $gh_env: $env_err"
        exit 1
      fi
    fi
    gh variable set GCP_PROJECT_ID --env "$gh_env" --body "$PROJECT_ID"
    gh variable set GCP_REGION --env "$gh_env" --body "$REGION"
    gh variable set GCP_WORKLOAD_IDENTITY_PROVIDER --env "$gh_env" --body "$WIF_PROVIDER"
    gh variable set GCP_SERVICE_ACCOUNT --env "$gh_env" --body "$SA_EMAIL"
    echo "  ✅ GitHub Environment $gh_env: GCP_PROJECT_ID, GCP_REGION, GCP_WORKLOAD_IDENTITY_PROVIDER, GCP_SERVICE_ACCOUNT"
  done <<< "$GH_ENVS"
fi
gh variable set SYSTEM_NAME --body "$SYSTEM"

echo "  ✅ GCP_PROJECT_ID = $PROJECT_ID"
echo "  ✅ GCP_REGION = $REGION"
echo "  ✅ GCP_WORKLOAD_IDENTITY_PROVIDER"
echo "  ✅ GCP_SERVICE_ACCOUNT = $SA_EMAIL"
echo "  ✅ SYSTEM_NAME = $SYSTEM"

# Neon: one project named after the system, one database per stack (+ Keycloak's), all owned by the default role.
# Runs on every setup, so a variant added later gets its databases even though the credentials already exist.
# Sets NEON_PROJECT_ID
ensure_neon() {
  neon_resolve_org || exit 1
  NEON_PROJECT_ID=$(neon_find_project "$SYSTEM") || exit 1
  if [[ -z "$NEON_PROJECT_ID" ]]; then
    echo "  Creating Neon project '$SYSTEM' ($NEON_REGION)..."
    NEON_PROJECT_ID=$(neon_cli projects create --name "$SYSTEM" --region-id "$NEON_REGION" ${NEON_ORG_ARGS[@]+"${NEON_ORG_ARGS[@]}"} \
      --no-secrets -o json | jq -r '.project.id // .id')
  fi
  echo "  ✅ Neon project: $SYSTEM ($NEON_PROJECT_ID)"

  local existing db
  existing=$(neon_cli databases list --project-id "$NEON_PROJECT_ID" -o json | neon_items databases | jq -r '.[].name')
  # Acceptance has a real and a stub stack per flavor; QA and production one each. Legacy suites run on
  # Docker Compose only, so they need no databases here. Only the selected flavors (FLAVORS) get theirs.
  local dbs=() flavor
  for flavor in "${SELECTED_FLAVORS[@]}"; do
    dbs+=("${DB_PREFIX}_${flavor//-/_}"_{real,stub,qa,production})
  done
  [[ "$KEYCLOAK" == true ]] && dbs+=("${DB_PREFIX}_keycloak")
  for db in "${dbs[@]}"; do
    if grep -qx "$db" <<< "$existing"; then
      echo "  ✅ Database $db exists"
    else
      neon_cli databases create --project-id "$NEON_PROJECT_ID" --name "$db" --owner-name "$NEON_ROLE" -o json > /dev/null
      echo "  ✅ Created database $db"
    fi
  done
}

# Sets db_json ({host, port, user, password}) for the direct (non-pooler) endpoint
read_neon_credentials() {
  # Direct endpoint (Flyway and Keycloak need session features the pooler lacks); parse with node so
  # percent-encoded password characters are decoded. Host, user and password are the same for every
  # database of the project, so any one of them serves.
  local conn
  conn=$(neon_cli connection-string --project-id "$NEON_PROJECT_ID" --role-name "$NEON_ROLE" \
    --database-name "${DB_PREFIX}_${SELECTED_FLAVORS[0]//-/_}_real" | grep -E '^postgres(ql)?://' | tail -1)
  if [[ -z "$conn" ]]; then
    echo "❌ Could not read the Neon connection string for project $NEON_PROJECT_ID."
    exit 1
  fi
  db_json=$(node -e 'const u = new URL(process.argv[1]); console.log(JSON.stringify({host: u.hostname, port: u.port || "5432",
    user: decodeURIComponent(u.username), password: decodeURIComponent(u.password)}))' "$conn")
}

# Secret Manager values (created empty by Terraform; values never go through Terraform state)
secret_has_version() {
  # stderr dropped: gcloud warns "filter keys were not present" whenever a secret has no versions yet
  [[ -n "$(gcloud secrets versions list "$1" --project="$PROJECT_ID" --filter=state:ENABLED --limit=1 --format='value(name)' 2> /dev/null)" ]]
}

echo ""
echo "Provisioning Neon (neonctl)..."
ensure_neon

if secret_has_version "$SYSTEM-db"; then
  echo "  ✅ Neon credentials already stored ($SYSTEM-db)"
else
  read_neon_credentials
  echo -n "$db_json" | gcloud secrets versions add "$SYSTEM-db" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
  echo "  ✅ Stored $SYSTEM-db"
fi

if [[ "$KEYCLOAK" != true ]]; then
  echo "  (skipped the Keycloak and production monolith sign-in secrets: KEYCLOAK=false)"
elif secret_has_version "$SYSTEM-keycloak-admin-password"; then
  echo "  ✅ Keycloak admin password already stored"
else
  # Nobody types this password (the pipeline reads it from Secret Manager), so generate it unless
  # KC_ADMIN_PASSWORD is set; a fresh setup then runs without stopping for input
  if [[ -z "${KC_ADMIN_PASSWORD:-}" ]]; then
    KC_ADMIN_PASSWORD=$(openssl rand -base64 24)
    echo "  Generated a Keycloak admin password. Read it back with:"
    echo "    gcloud secrets versions access latest --secret=$SYSTEM-keycloak-admin-password --project=$PROJECT_ID"
  fi
  echo -n "$KC_ADMIN_PASSWORD" | gcloud secrets versions add "$SYSTEM-keycloak-admin-password" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
  echo "  ✅ Stored $SYSTEM-keycloak-admin-password"
fi

# Production monolith OIDC client secret: random, never typed or committed. deploy-keycloak sets it on the
# production realm's monolith client (docker/keycloak) and the production monolith reads it via --set-secrets.
if [[ "$KEYCLOAK" != true ]]; then
  :
elif secret_has_version "$SYSTEM-monolith-client-secret"; then
  echo "  ✅ Monolith production client secret already stored"
else
  openssl rand -base64 32 | tr -d '\n' | gcloud secrets versions add "$SYSTEM-monolith-client-secret" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
  echo "  ✅ Stored $SYSTEM-monolith-client-secret"
fi

# Production TypeScript monolith session secret: random, never typed or committed. It seals the session and
# login cookies; the production monolith-typescript reads it via --set-secrets AUTH_SESSION_SECRET.
if [[ "$KEYCLOAK" != true ]]; then
  :
elif secret_has_version "$SYSTEM-monolith-session-secret"; then
  echo "  ✅ Monolith production session secret already stored"
else
  openssl rand -base64 32 | tr -d '
' | gcloud secrets versions add "$SYSTEM-monolith-session-secret" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
  echo "  ✅ Stored $SYSTEM-monolith-session-secret"
fi

# Custom domains of the permanent environments and Keycloak (opt-in; see setup-custom-domains.sh)
if [[ -n "${ACC_DOMAIN:-}${E2E_DOMAIN:-}${QA_DOMAIN:-}${PROD_DOMAIN:-}${KEYCLOAK_DOMAIN:-}" ]]; then
  echo ""
  PROJECT_ID="$PROJECT_ID" REGION="$REGION" SYSTEM="$SYSTEM" ../setup-custom-domains.sh   # cwd is terraform/ (see above)
fi

# GitHub secrets the cloud workflows need (not created by this script)
echo ""
MISSING_GH_SECRETS=()
repo_secrets=$(gh secret list --json name --jq '.[].name')
# Organization secrets shared with this repo satisfy the workflows too (best-effort: user repos have none)
org_secrets=$(gh api "repos/$REPO/actions/organization-secrets" --paginate --jq '.secrets[].name' 2> /dev/null) || org_secrets=""
GH_SECRETS=(GHCR_TOKEN WORKFLOW_TOKEN)
[[ "$KEYCLOAK" == true ]] && GH_SECRETS+=(KEYCLOAK_TEST_ADMIN_CLIENT_SECRET)
for s in "${GH_SECRETS[@]}"; do
  if grep -qx "$s" <<< "$repo_secrets"; then
    echo "  ✅ GitHub secret $s exists"
  elif grep -qx "$s" <<< "$org_secrets"; then
    echo "  ✅ GitHub secret $s exists (organization secret)"
  else
    echo "  ⚠️  GitHub secret $s is missing"
    MISSING_GH_SECRETS+=("$s")
  fi
done

echo ""

# Extension point: a system made from shop adds its own setup steps in setup-gcp.local.sh (next to this script),
# which the sync from shop never overwrites. It runs after the core steps; a failure stops the setup.
if [[ -f ../setup-gcp.local.sh ]]; then   # cwd is terraform/ (see above)
  echo "Running setup-gcp.local.sh..."
  (cd .. && PROJECT_ID="$PROJECT_ID" REGION="$REGION" SYSTEM="$SYSTEM" REPO="$REPO" bash ./setup-gcp.local.sh)   # from the repo root
  echo "  ✅ setup-gcp.local.sh done"
  echo ""
fi

echo "========================================="
echo " Setup Complete!"
echo "========================================="
echo ""
echo "  GCP Project:  $PROJECT_ID"
echo "  Region:       $REGION"
echo "  Cost:         ~\$0/month in normal use (free tier); see terraform/README.md#cost"
echo "  Kill-switch:  billing is unlinked once this month's cost passes ${BILLING_KILL_SWITCH_AMOUNT:-5} (billing account currency)"
echo ""
if (( ${#MISSING_GH_SECRETS[@]} > 0 )); then
  echo "  ⚠️  MANUAL STEP before triggering the workflow — set the missing GitHub secrets:"
  for s in "${MISSING_GH_SECRETS[@]}"; do
    echo "    gh secret set $s"
  done
  echo "    (GHCR_TOKEN: PAT with write:packages, which the cloud stages use to tag and publish images; WORKFLOW_TOKEN: PAT with repo + workflow)"
  if [[ " ${MISSING_GH_SECRETS[*]} " == *" KEYCLOAK_TEST_ADMIN_CLIENT_SECRET "* ]]; then
    echo "    (KEYCLOAK_TEST_ADMIN_CLIENT_SECRET: a random string, e.g. --body \"\$(openssl rand -base64 32)\", the secret of the acceptance realm's system-test admin service account (docker/keycloak), which the system tests create customers with)"
  fi
  echo ""
fi
echo "  Next steps:"
echo "    - Trigger the acceptance stage of a flavor: gh workflow run <architecture>-<language>-acceptance-stage.yml"
echo "                       (gh workflow list shows the workflow names; flavors set up: ${SELECTED_FLAVORS[*]})"
echo "    - To tear down:    ./teardown-gcp.sh   (GCP project, Neon project, GitHub variables; ./teardown-gcp.sh --env <name> removes one environment only)"
echo ""

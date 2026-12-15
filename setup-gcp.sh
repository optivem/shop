#!/usr/bin/env bash
set -euo pipefail

# Setup Google Cloud infrastructure using Terraform
# Prerequisite: gcloud, gh, neonctl (database.provider neon) and yq (to read cloud.yaml) authenticated/installed, and a GCP billing account;
#   with --env acceptance|qa|production and database.provider neon also psql (the environment's own database role)
# Settings: cloud.yaml in the repo root (system name, database, sign-in, GCP region, kill-switch amount, Cloud Run
#   sizes, custom domains); every key and its default: terraform/README.md, "Cloud settings (cloud.yaml)".
#   Without cloud.yaml every setting takes its default.
# Optional: BILLING_KILL_SWITCH_AMOUNT=<whole number> overrides defaults.kill-switch-amount for this run; after the
#   kill-switch has fired, re-run with a higher amount: the script raises the limit and links billing again before
#   Terraform runs (raise kill-switch-amount in cloud.yaml too, or the next plain run lowers it again)
# Optional: KC_ADMIN_PASSWORD=<password> sets the Keycloak admin password on first setup (default: generated)
# Optional: FLAVORS="<architecture>-<language> ..." creates the Neon databases of only these flavors (space or comma
#   separated; architecture monolith|multitier, language java|dotnet|typescript), e.g. FLAVORS=multitier-java.
#   Default: all six. Re-running with more flavors adds the missing databases; it never deletes any.
# Custom domains (environments.<env>.domain, environments.<env>.auth-domain and auth.domain in cloud.yaml) run
#   setup-custom-domains.sh, whose header lists what you need first (domain verified for your gcloud account, a CNAME
#   to ghs.googlehosted.com). With --env, KEYCLOAK_DOMAIN (the environment's Keycloak domain) goes on the
#   environment's GitHub Environments, not the repo variable
# Usage: ./setup-gcp.sh [--yes] [--env <name>]
#   --yes applies Terraform plans that change/destroy resources without asking.
#   --env <name> (lowercase, [a-z][a-z0-9-]{0,19}) sets up that environment on its own: its own GCP project, Terraform
#   state (prefix <owner/repo>/<name>) and GitHub Environment variables (GCP_PROJECT_ID, GCP_REGION,
#   GCP_WORKLOAD_IDENTITY_PROVIDER, GCP_SERVICE_ACCOUNT) on every GitHub Environment of the stage:
#     acceptance: acceptance, <architecture>-<language>-acceptance     qa: qa, <architecture>-<language>-qa
#     production: production, production-release, <architecture>-<language>-production
#     any other name: a GitHub Environment of that name
#   With database.provider neon, acceptance, qa and production also get their own Neon role, <system>_<env>, which owns
#   only that environment's databases, and its credentials in the project's <system>-db secret (terraform/neon.sh)
#   Without --env: one project for the whole system, state prefix <owner/repo>, repo-level variables.

# The script cd's into terraform/ later, so files sourced after that use this absolute path
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# The repo whose cloud.yaml, setup-gcp.local.sh, docker/keycloak/Dockerfile and .tmp/logs the run uses: CLOUD_REPO_ROOT
# when set (the scripts run from a copy in another folder), else the script's own folder. Exported, so the
# scripts this one runs (check-prereqs.sh, terraform/cloud-settings.sh) read the same repo.
REPO_ROOT="$(cd "${CLOUD_REPO_ROOT:-$SCRIPT_DIR}" && pwd)"
export CLOUD_REPO_ROOT="$REPO_ROOT"

# shellcheck source=terraform/prompt.sh
source "$(dirname "$0")/terraform/prompt.sh"
# shellcheck source=terraform/timing.sh
source "$(dirname "$0")/terraform/timing.sh"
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

# Check the tools first, before cloud.yaml is read (that needs yq): every missing tool is listed with its
# install line (winget, brew, or a link), so one round of installs is enough.
step_start "Checking prerequisites"
echo "Checking prerequisites..."
if ! "$(dirname "$0")/check-prereqs.sh" --cloud; then
  echo "❌ Install the missing tools above (then restart the terminal; in VS Code, restart VS Code), then run this script again." >&2
  exit 1
fi

# Settings from cloud.yaml (terraform/README.md, "Cloud settings"): the environment's section over defaults.
# Checked before anything is created.
# shellcheck source=terraform/cloud-settings.sh
source "$(dirname "$0")/terraform/cloud-settings.sh"
cloud_settings_load "$ENVIRONMENT" || exit 1
SYSTEM_NAME="$CS_SYSTEM"
BILLING_KILL_SWITCH_AMOUNT="${BILLING_KILL_SWITCH_AMOUNT:-$CS_KILL_SWITCH_AMOUNT}"
GCP_REGION="$CS_GCP_REGION"

# Sign-in: auth.provider, detected from the Keycloak image when unset (cloud_settings_load checked it against the database)
KEYCLOAK="$CS_HAS_KEYCLOAK"

# Custom domains from cloud.yaml: the run maps the domains of the environments it sets up: all without --env;
# acceptance (with its e2e stack), qa or production with --env, each with its Keycloak domain (cs_auth_domain: the
# environment's auth-domain, else auth.domain), since the environment's own project runs its own Keycloak.
ACC_DOMAIN="" E2E_DOMAIN="" QA_DOMAIN="" PROD_DOMAIN="" KEYCLOAK_DOMAIN=""   # never taken from the caller's environment
cs_map_domain() {   # <variable> <environment whose domain it is>
  local name="$1"
  case "$ENVIRONMENT" in
    "") ;;
    acceptance) [[ "$2" == acceptance || "$2" == e2e || "$2" == auth ]] || return 0 ;;
    *) [[ "$2" == "$ENVIRONMENT" || "$2" == auth ]] || return 0 ;;
  esac
  if [[ "$2" == auth ]]; then printf -v "$name" '%s' "$(cs_auth_domain "$ENVIRONMENT")"; else printf -v "$name" '%s' "$(cs_domain "$2")"; fi
}
cs_map_domain ACC_DOMAIN acceptance
cs_map_domain E2E_DOMAIN e2e
cs_map_domain QA_DOMAIN qa
cs_map_domain PROD_DOMAIN production
cs_map_domain KEYCLOAK_DOMAIN auth

# Mirror everything (stdout and stderr, prompts included) to a log file, so a run can be followed
# or reviewed later (newest: ls -t .tmp/logs/setup-gcp-*.log | head -1); .tmp/ is gitignored.
LOG_DIR="$REPO_ROOT/.tmp/logs"
mkdir -p "$LOG_DIR"
LOG_FILE="$LOG_DIR/setup-gcp-$(date -u +%Y%m%dT%H%M%SZ).log"
exec > >(tee -a "$LOG_FILE") 2>&1
echo "Log: $LOG_FILE"

echo "========================================="
echo " GCP Infrastructure Setup (Terraform)"
echo "========================================="
echo ""

# The database provider of cloud.yaml (database.provider); terraform/database.sh lists what each provides
# shellcheck source=terraform/database.sh
source "$(dirname "$0")/terraform/database.sh"
db_load_provider "$CS_DB_PROVIDER"
# shellcheck source=terraform/kill-switch.sh
source "$(dirname "$0")/terraform/kill-switch.sh"

PREREQ_OK=true
GCP_ACCOUNT=$(gcloud auth list --filter=status:ACTIVE --format="value(account)" 2> /dev/null | head -1) || GCP_ACCOUNT=""
[[ -n "$GCP_ACCOUNT" ]] && echo "  ✅ Google Cloud account: $GCP_ACCOUNT"

db_check_auth || PREREQ_OK=false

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
step_start "Checking the Terraform state project"
echo "Checking Terraform state project..."
STATE_PROJECT=$(ensure_state_project)
echo "  ✅ State project: $STATE_PROJECT"
echo ""

# Get or prompt for billing account
step_start "Checking the GCP billing account"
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
step_start "Checking the billing kill-switch"
echo "Checking the billing kill-switch..."
restore_billing_if_killed "$BILLING_ACCOUNT" "$STATE_PROJECT" "$BILLING_KILL_SWITCH_AMOUNT" "$AUTO_APPROVE" "$ENVIRONMENT"
echo ""

# Initialize Terraform
step_start "Initializing Terraform"
echo "Initializing Terraform (remote state in GCS)..."
cd "$(dirname "$0")/terraform"
STATE_BUCKET=$(ensure_state_backend "$STATE_PROJECT" "$BILLING_ACCOUNT")
echo "  ✅ State: gs://$STATE_BUCKET/$STATE_PREFIX"
use_state_project_for_quota "$STATE_PROJECT"
init_state_backend "$STATE_BUCKET" "$STATE_PREFIX"

# Plan
echo ""
step_start "Planning infrastructure"
echo "Planning infrastructure..."
TF_VARS=(-var="github_repo=$REPO" -var="billing_account_id=$BILLING_ACCOUNT" -var="system_name=${SYSTEM_NAME:-}" -var="keycloak=$KEYCLOAK" -var="database_provider=$CS_DB_PROVIDER" -var="environment=$ENVIRONMENT"
  -var="region=$GCP_REGION" -var="billing_kill_switch_amount=$BILLING_KILL_SWITCH_AMOUNT")
terraform plan "${TF_VARS[@]}" -out=tfplan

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
  ask "Proceed with applying? (yes/no) " PROCEED || PROCEED=""
  if [[ "$PROCEED" != "yes" ]]; then
    echo "Cancelled. Run './setup-gcp.sh${ENVIRONMENT:+ --env $ENVIRONMENT}' again to continue."
    rm -f tfplan
    exit 0
  fi
fi

if [[ -n "$RISKY" || "$CREATES" -gt 0 ]]; then
  echo ""
  step_start "Applying infrastructure"
  echo "Applying infrastructure ($CREATES to add${RISKY:+, plus the changes above})..."
  apply_retrying_propagation_403 tfplan "${TF_VARS[@]}"
fi
rm -f tfplan

# Get outputs
echo ""
echo "✅ Infrastructure ready"
echo ""
step_start "Retrieving outputs"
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
step_start "Configuring the GitHub repository"
echo "Configuring GitHub repository..."
if [[ -z "$ENVIRONMENT" ]]; then
  gh variable set GCP_PROJECT_ID --body "$PROJECT_ID"
  gh variable set GCP_REGION --body "$REGION"
  gh variable set GCP_WORKLOAD_IDENTITY_PROVIDER --body "$WIF_PROVIDER"
  gh variable set GCP_SERVICE_ACCOUNT --body "$SA_EMAIL"
else
  # The environment's own project: variables go on each GitHub Environment of the stage (created when missing)
  GH_ENVS=$(github_environments_for "$ENVIRONMENT" "${SELECTED_FLAVORS[@]}")   # a failure stops here (set -e)
  while IFS= read -r gh_env <&3; do   # fd 3: the gh calls inside must not read the list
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
  done 3<<< "$GH_ENVS"
fi
gh variable set SYSTEM_NAME --body "$SYSTEM"

echo "  ✅ GCP_PROJECT_ID = $PROJECT_ID"
echo "  ✅ GCP_REGION = $REGION"
echo "  ✅ GCP_WORKLOAD_IDENTITY_PROVIDER"
echo "  ✅ GCP_SERVICE_ACCOUNT = $SA_EMAIL"
echo "  ✅ SYSTEM_NAME = $SYSTEM"

# Secret Manager values (created empty by Terraform; values never go through Terraform state)
# shellcheck source=terraform/secrets-check.sh
source "$SCRIPT_DIR/terraform/secrets-check.sh"   # absolute: the script has cd'd into terraform/ by now

echo ""
step_start "Provisioning the database ($CS_DB_PROVIDER)"
echo "Provisioning the database ($CS_DB_PROVIDER)..."
db_provision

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

# Every required runtime secret must hold a value now: an empty one would only fail later, at deploy-keycloak
echo ""
step_start "Checking the runtime secrets"
echo "Checking the runtime secrets have a value..."
REQUIRED_SECRETS=()
# database.provider none: no databases and no <system>-db secret (terraform/database.sh)
if [[ "$CS_DB_PROVIDER" != none ]]; then
  REQUIRED_SECRETS+=("$SYSTEM-db")
fi
if [[ "$KEYCLOAK" == true ]]; then
  REQUIRED_SECRETS+=("$SYSTEM-keycloak-admin-password" "$SYSTEM-monolith-client-secret" "$SYSTEM-monolith-session-secret")
fi
if (( ${#REQUIRED_SECRETS[@]} )) && ! require_secret_versions "${REQUIRED_SECRETS[@]}"; then
  echo "❌ Setup incomplete: the secrets above have no value. Store one (gcloud secrets versions add <secret> --data-file=- --project=$PROJECT_ID) and run this script again." >&2
  exit 1
fi

# Custom domains of the permanent environments and Keycloak (opt-in; see setup-custom-domains.sh)
if [[ -n "${ACC_DOMAIN:-}${E2E_DOMAIN:-}${QA_DOMAIN:-}${PROD_DOMAIN:-}${KEYCLOAK_DOMAIN:-}" ]]; then
  echo ""
  export ACC_DOMAIN E2E_DOMAIN QA_DOMAIN PROD_DOMAIN KEYCLOAK_DOMAIN
  # With --env, KEYCLOAK_DOMAIN goes on the environment's GitHub Environments (GH_ENVS, set above), so the stage's
  # jobs there sign in against this project's Keycloak; the repo variable stays for the main project's environments
  PROJECT_ID="$PROJECT_ID" REGION="$REGION" SYSTEM="$SYSTEM" GH_ENVS="${GH_ENVS:-}" \
    ../setup-custom-domains.sh   # cwd is terraform/ (see above)
fi

# GitHub secrets the cloud workflows need (not created by this script)
echo ""
step_start "Checking the GitHub secrets"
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

# Extension point: a system made from shop adds its own setup steps in setup-gcp.local.sh (in the repo root, $REPO_ROOT),
# which the sync from shop never overwrites. It runs after the core steps; a failure stops the setup.
if [[ -f "$REPO_ROOT/setup-gcp.local.sh" ]]; then
  echo "Running setup-gcp.local.sh..."
  (cd "$REPO_ROOT" && PROJECT_ID="$PROJECT_ID" REGION="$REGION" SYSTEM="$SYSTEM" REPO="$REPO" bash ./setup-gcp.local.sh)   # from the repo root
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
echo "  Kill-switch:  billing is unlinked once this month's cost passes $BILLING_KILL_SWITCH_AMOUNT (billing account currency)"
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

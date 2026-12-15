#!/usr/bin/env bash
set -euo pipefail

# Tear down what setup-gcp.sh creates: the GCP project (Terraform), the Neon project
# and the GitHub repo variables
#
# Usage: ./teardown-gcp.sh [--env <name>]
#   --env <name> tears down only that environment (see setup-gcp.sh): its GCP project, found through the Terraform
#   state under <owner/repo>/<name>, and the GCP_* variables setup-gcp.sh set on its GitHub Environments (the GitHub
#   Environments themselves stay: they may hold protection rules and secrets). With database.provider neon, acceptance,
#   qa and production also lose their own Neon role and databases (terraform/neon.sh); the Neon project and the
#   repo-level variables belong to the whole system, so they stay. Other environments are left alone.
# Settings: the system name comes from the Terraform state, else from cloud.yaml's system (terraform/README.md,
#   "Cloud settings"), else from the repo name.

# The repo whose cloud.yaml and teardown-gcp.local.sh the run uses: CLOUD_REPO_ROOT when set (the scripts run from a
# copy in another folder), else the script's own folder. Exported, so terraform/cloud-settings.sh reads the same repo.
REPO_ROOT="$(cd "${CLOUD_REPO_ROOT:-$(dirname "$0")}" && pwd)"
export CLOUD_REPO_ROOT="$REPO_ROOT"

# shellcheck source=terraform/prompt.sh
source "$(dirname "$0")/terraform/prompt.sh"
# shellcheck source=terraform/timing.sh
source "$(dirname "$0")/terraform/timing.sh"
# shellcheck source=terraform/state-backend.sh
source "$(dirname "$0")/terraform/state-backend.sh"
parse_script_args false "$@" || exit 1
[[ -z "$ENVIRONMENT" ]] || validate_environment_name "$ENVIRONMENT" || exit 1

# shellcheck source=terraform/cloud-settings.sh
source "$(dirname "$0")/terraform/cloud-settings.sh"
cloud_settings_load "$ENVIRONMENT" || exit 1

echo "========================================="
echo " GCP Infrastructure Teardown${ENVIRONMENT:+ ($ENVIRONMENT environment)}"
echo "========================================="
echo ""

step_start "Checking prerequisites and what exists"
# Check prerequisites
if ! command -v terraform &> /dev/null; then
  echo "❌ terraform CLI not found."
  exit 1
fi

if ! command -v gh &> /dev/null; then
  echo "❌ gh CLI not found."
  exit 1
fi

if ! command -v gcloud &> /dev/null; then
  echo "❌ gcloud CLI not found."
  exit 1
fi

# The database provider of cloud.yaml (database.provider): neon, or none (nothing to delete)
# shellcheck source=terraform/database.sh
source "$(dirname "$0")/terraform/database.sh"
db_load_provider "$CS_DB_PROVIDER"
DB_NEEDS_PSQL=false   # dropping an environment's Neon role and databases needs no psql
db_check_auth || exit 1

# Terraform credentials: ADC if present, else the 'gcloud auth login' session token
if ! gcloud auth application-default print-access-token &> /dev/null; then
  GOOGLE_OAUTH_ACCESS_TOKEN=$(gcloud auth print-access-token) || { echo "❌ Run: gcloud auth login --no-launch-browser"; exit 1; }
  export GOOGLE_OAUTH_ACCESS_TOKEN
fi

REPO=$(gh repo view --json nameWithOwner -q '.nameWithOwner')

# Find the project through the remote state (works from any clone/machine)
cd "$(dirname "$0")/terraform"
STATE_PROJECT=$(find_state_project)
PROJECT_ID=""
SYSTEM=""
if [[ -n "$STATE_PROJECT" ]]; then
  init_state_backend "${STATE_PROJECT}-tfstate" "$REPO${ENVIRONMENT:+/$ENVIRONMENT}" > /dev/null
  # -json, not -raw: with no outputs, -raw prints a warning to stdout and still exits 0
  # An empty state prints {}; any error (auth, unreadable state) stops here rather than reading as "already clean"
  OUTPUTS=$(terraform output -json) || { echo "❌ Could not read the Terraform outputs of state ${REPO}${ENVIRONMENT:+/$ENVIRONMENT} (see the error above)."; exit 1; }
  PROJECT_ID=$(jq -r '.project_id.value // empty' <<< "$OUTPUTS")
  SYSTEM=$(jq -r '.system_name.value // empty' <<< "$OUTPUTS")
fi
cd - > /dev/null

# Re-runs are idempotent: with no project in the state (already torn down), still clean
# up whatever is left in Neon and GitHub. Derive the name the way terraform/main.tf does.
if [[ -z "$SYSTEM" ]]; then
  SYSTEM="${CS_SYSTEM:-$(echo "${REPO#*/}" | tr '[:upper:]' '[:lower:]' | sed 's/[^a-z0-9-]/-/g' | cut -c1-14 | sed 's/^-*//; s/-*$//')}"
fi

# Where the variables live, for the messages: "Environment <name>" (--env) or "repo"
VARIABLES_SCOPE="${ENVIRONMENT:+Environment $ENVIRONMENT}"
VARIABLES_SCOPE="${VARIABLES_SCOPE:-repo}"

# Each entry is "<github-environment>:<variable>" (--env) or "<variable>" (repo level)
LEFTOVER_VARIABLES=()
if [[ -z "$ENVIRONMENT" ]]; then
  GH_VARIABLES=(GCP_PROJECT_ID GCP_REGION GCP_WORKLOAD_IDENTITY_PROVIDER GCP_SERVICE_ACCOUNT SYSTEM_NAME ACC_DOMAIN E2E_DOMAIN QA_DOMAIN PROD_DOMAIN KEYCLOAK_DOMAIN)
  EXISTING_VARIABLES=$(gh variable list --json name -q '.[].name')
  for v in "${GH_VARIABLES[@]}"; do
    grep -qx "$v" <<< "$EXISTING_VARIABLES" && LEFTOVER_VARIABLES+=("$v")
  done
else
  GH_VARIABLES=(GCP_PROJECT_ID GCP_REGION GCP_WORKLOAD_IDENTITY_PROVIDER GCP_SERVICE_ACCOUNT)
  # Every flavor the setup may have covered (FLAVORS narrows it), so no environment variable is left behind
  all_flavors="${FLAVORS:-multitier-java multitier-dotnet multitier-typescript monolith-java monolith-dotnet monolith-typescript}"
  read -r -a ALL_FLAVORS <<< "${all_flavors//,/ }"
  GH_ENVS=$(github_environments_for "$ENVIRONMENT" "${ALL_FLAVORS[@]}")   # a failure stops here (set -e)
  while IFS= read -r gh_env <&3; do   # fd 3: the gh calls inside must not read the list
    # A GitHub Environment that does not exist (HTTP 404) has no variables; any other failure stops here
    if ! env_vars=$(gh variable list --env "$gh_env" --json name -q '.[].name' 2>&1); then
      if [[ "$env_vars" == *"HTTP 404"* || "$env_vars" == *"not found"* ]]; then env_vars=""
      else echo "❌ Could not list the variables of GitHub Environment $gh_env: $env_vars" >&2; exit 1; fi
    fi
    for v in "${GH_VARIABLES[@]}"; do
      grep -qx "$v" <<< "$env_vars" && LEFTOVER_VARIABLES+=("$gh_env:$v")
    done
  done 3<<< "$GH_ENVS"
fi

if [[ -z "$ENVIRONMENT" ]]; then
  db_find || exit 1
else
  # Only the environment's own role and databases; the shared project and the other environments' stay
  DB_PREFIX="${SYSTEM//-/_}"   # as setup-gcp.sh: Postgres identifiers can't hold the hyphen
  KEYCLOAK="$CS_HAS_KEYCLOAK"
  SELECTED_FLAVORS=("${ALL_FLAVORS[@]}")
  db_find_env || exit 1
fi

echo "  GCP Project: ${PROJECT_ID:-(none in the Terraform state)}"
echo "  Databases ($CS_DB_PROVIDER): ${DB_TEARDOWN:-(none)}"
echo "  GitHub $VARIABLES_SCOPE variables: ${LEFTOVER_VARIABLES[*]:-(none)}"
echo ""

if [[ -z "$PROJECT_ID" && -z "$DB_TEARDOWN" && ${#LEFTOVER_VARIABLES[@]} -eq 0 ]]; then
  echo "✅ Nothing to tear down — already clean."
  exit 0
fi

echo "⚠️  This will permanently delete:"
[[ -n "$PROJECT_ID" ]] && echo "     - GCP project '$PROJECT_ID' and ALL its resources"
[[ -n "$DB_TEARDOWN" ]] && echo "     - $DB_TEARDOWN"
[[ ${#LEFTOVER_VARIABLES[@]} -gt 0 ]] && echo "     - GitHub $VARIABLES_SCOPE variables: ${LEFTOVER_VARIABLES[*]}"
echo ""
step_start "Waiting for the confirmation"
CONFIRM_VALUE="${PROJECT_ID:-$SYSTEM}"
if [[ -n "$PROJECT_ID" ]]; then
  ask "  Are you sure? Type the GCP project ID to confirm: " CONFIRM || CONFIRM=""
else
  ask "  Are you sure? Type the system name ($SYSTEM) to confirm: " CONFIRM || CONFIRM=""
fi

if [[ "$CONFIRM" != "$CONFIRM_VALUE" ]]; then
  echo "  Aborted."
  exit 0
fi

echo ""

# Extension point: a system made from shop removes its own additions in teardown-gcp.local.sh (in the repo root, $REPO_ROOT),
# which the sync from shop never overwrites. It runs before the core steps, while the project still exists;
# a failure stops the teardown before anything is deleted.
if [[ -f "$REPO_ROOT/teardown-gcp.local.sh" ]]; then
  step_start "Running teardown-gcp.local.sh"
  echo "Running teardown-gcp.local.sh..."
  (cd "$REPO_ROOT" && PROJECT_ID="$PROJECT_ID" SYSTEM="$SYSTEM" REPO="$REPO" ENVIRONMENT="$ENVIRONMENT" bash ./teardown-gcp.local.sh)   # from the repo root
  echo "  ✅ teardown-gcp.local.sh done"
  echo ""
fi

step_start "Step 1/3: Destroying infrastructure with Terraform"
echo "Step 1/3: Destroying infrastructure with Terraform..."
if [[ -n "$PROJECT_ID" ]]; then
  # Billing account (needed for terraform destroy)
  use_state_project_for_quota "$STATE_PROJECT"
  BILLING_ACCOUNT=$(gcloud billing accounts list --billing-project="$STATE_PROJECT" --format="value(name)" --limit=1) || {
    rc=$?
    echo "  ⚠️  'gcloud billing accounts list' failed (exit $rc) — see stderr above; continuing without billing account" >&2
    BILLING_ACCOUNT=""
  }

  # Terraform destroy
  cd "$(dirname "$0")/terraform"
  terraform destroy \
    -var="github_repo=$REPO" \
    -var="billing_account_id=$BILLING_ACCOUNT" \
    -var="system_name=$SYSTEM" \
    -var="environment=$ENVIRONMENT" \
    -var="region=$CS_GCP_REGION" \
    -var="database_provider=$CS_DB_PROVIDER" \
    -auto-approve

  echo "  ✅ GCP infrastructure destroyed"
  cd - > /dev/null
else
  echo "  (skipped: no GCP project in the Terraform state)"
fi
echo ""

step_start "Step 2/3: Deleting the databases ($CS_DB_PROVIDER)"
echo "Step 2/3: Deleting the databases ($CS_DB_PROVIDER)..."
if [[ -n "$DB_TEARDOWN" ]]; then
  if [[ -n "$ENVIRONMENT" ]]; then db_delete_env; else db_delete; fi
else
  echo "  (skipped: nothing to delete)"
fi
echo ""

# Remove GitHub variables
step_start "Step 3/3: Removing GitHub $VARIABLES_SCOPE variables"
echo "Step 3/3: Removing GitHub $VARIABLES_SCOPE variables..."
# Best-effort deletes — variable/secret may already be gone. Soft-fail but
# surface any non-"not found" stderr so auth/scope issues stay visible.
GH_DELETE_FAILED=0
delete_gh_thing() {
  local kind="$1"  # "variable" or "secret"
  local name="$2"
  local gh_env="${3:-}"  # GitHub Environment (--env); empty = repo level
  local err rc
  err=$(gh "$kind" delete "$name" ${gh_env:+--env "$gh_env"} 2>&1) && return 0
  rc=$?
  if [[ "$err" == *"could not find"* || "$err" == *"not found"* || "$err" == *"HTTP 404"* ]]; then
    echo "  (skipped $kind $name: not present)"
  else
    echo "  ⚠️  failed to delete $kind $name (exit $rc): $err" >&2
    GH_DELETE_FAILED=1
  fi
}
for v in "${LEFTOVER_VARIABLES[@]}"; do
  if [[ -n "$ENVIRONMENT" ]]; then
    delete_gh_thing variable "${v#*:}" "${v%%:*}"
  else
    delete_gh_thing variable "$v"
  fi
done
if [[ "$GH_DELETE_FAILED" == 1 ]]; then
  echo "  ⚠️  Some GitHub variables were not removed (see above)"
else
  echo "  ✅ GitHub variables removed"
fi
echo ""

echo "========================================="
if [[ "$GH_DELETE_FAILED" == 1 ]]; then
  echo " Teardown Complete — with warnings"
else
  echo " Teardown Complete!"
fi
echo "========================================="
echo ""
if [[ -n "$ENVIRONMENT" ]]; then
  echo "  The $ENVIRONMENT environment's GCP project, Neon role and databases have been removed; other environments and the Neon project are untouched."
else
  echo "  All GCP and Neon resources have been removed."
fi
if [[ "$GH_DELETE_FAILED" == 1 ]]; then
  echo "  ⚠️  Some GitHub repo variables could not be removed — see the warnings above"
  echo "     and delete them with: gh variable delete <name>"
fi
echo "  The shared Terraform state project ($STATE_PROJECT) is kept for other systems."
echo ""

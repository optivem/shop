#!/usr/bin/env bash
# Sourced by setup-gcp.sh / teardown-gcp.sh — remote Terraform state in GCS.
#
# One state project per Google account, found by label (so every machine and every
# scaffolded system finds the same one), holding one versioned bucket; each repo
# keeps its state under its own prefix (owner/repo, or owner/repo/<env> with --env).

STATE_PROJECT_LABEL="purpose=terraform-state"

# Prints the state project ID, or nothing if none exists yet
find_state_project() {
  gcloud projects list --filter="labels.${STATE_PROJECT_LABEL}" --format="value(projectId)" --limit=1
}

# Runs before anything else in GCP: a clean account has no project for gcloud to bill API calls to,
# so even 'gcloud billing accounts list' needs this one. Creates the state project if missing and
# enables the Cloud Billing API (idempotent); prints progress to stderr, project ID to stdout
ensure_state_project() {
  local project
  project=$(find_state_project)
  if [[ -z "$project" ]]; then
    project="tfstate-$(openssl rand -hex 3)"
    echo "  Creating Terraform state project $project..." >&2
    gcloud projects create "$project" --name="Terraform state" --labels="$STATE_PROJECT_LABEL" --quiet >&2
  fi
  gcloud services enable cloudbilling.googleapis.com --project="$project" --quiet >&2
  echo "$project"
}

# Links billing, enables storage and creates the bucket where missing (idempotent); prints progress to stderr, bucket name to stdout
ensure_state_backend() {
  local project="$1" billing_account="$2" bucket
  if [[ "$(gcloud billing projects describe "$project" --billing-project="$project" --format="value(billingEnabled)")" != "True" ]]; then
    echo "  Linking billing to $project..." >&2
    gcloud billing projects link "$project" --billing-account="$billing_account" --billing-project="$project" --quiet > /dev/null
  fi
  gcloud services enable storage.googleapis.com --project="$project" --quiet >&2
  bucket="${project}-tfstate"
  if ! gcloud storage buckets describe "gs://${bucket}" --project="$project" &> /dev/null; then
    echo "  Creating state bucket gs://${bucket}..." >&2
    gcloud storage buckets create "gs://${bucket}" --project="$project" --location=us-central1 \
      --uniform-bucket-level-access --public-access-prevention --quiet >&2
    gcloud storage buckets update "gs://${bucket}" --versioning --quiet >&2
  fi
  echo "$bucket"
}

# Points Application Default Credentials at a quota project, so Terraform stops warning about a missing one.
# Skipped when there are no ADC (Terraform then runs on the gcloud session token); a failure is not fatal
set_adc_quota_project() {
  local project="$1"
  gcloud auth application-default print-access-token &> /dev/null || return 0
  if gcloud auth application-default set-quota-project "$project" --quiet > /dev/null; then
    echo "  ✅ ADC quota project: $project" >&2
  else
    echo "  ⚠️  Could not set the ADC quota project to $project (see stderr above); continuing" >&2
  fi
}

# Bills Terraform's API calls to the state project. Without this they go to the project behind the
# credentials' OAuth client, which isn't ours and may not have the API enabled (403 SERVICE_DISABLED).
# Every API the provider calls must be enabled here too, so run after billing is linked (some require it).
# ADC move here too: a quota project left over from a torn-down system would fail the calls that ignore the
# exports. setup-gcp.sh moves them to the system's project once it exists.
# Not via $(...): the exports must reach the caller's shell
use_state_project_for_quota() {
  local project="$1"
  gcloud services enable cloudbilling.googleapis.com cloudresourcemanager.googleapis.com serviceusage.googleapis.com \
    iam.googleapis.com artifactregistry.googleapis.com secretmanager.googleapis.com \
    billingbudgets.googleapis.com pubsub.googleapis.com cloudfunctions.googleapis.com storage.googleapis.com \
    --project="$project" --quiet >&2
  export GOOGLE_BILLING_PROJECT="$project" USER_PROJECT_OVERRIDE=true
  set_adc_quota_project "$project"
}

# terraform init against the bucket; migrates a pre-existing local state file into it
init_state_backend() {
  local bucket="$1" repo="$2"
  local args=(-input=false -backend-config="bucket=${bucket}" -backend-config="prefix=${repo}")
  if [[ -s terraform.tfstate ]]; then
    echo "  Migrating local terraform.tfstate to gs://${bucket}/${repo}..."
    terraform init "${args[@]}" -migrate-state -force-copy
  else
    terraform init "${args[@]}" -reconfigure
  fi
}

# --env <name>: one GCP project, Terraform state prefix and set of GitHub Environment variables per environment.
# Fails fast on a name that is not a lowercase word of 1-20 chars
validate_environment_name() {
  local name="$1"
  if [[ ! "$name" =~ ^[a-z][a-z0-9-]{0,19}$ ]]; then
    echo "❌ Invalid --env '$name': use a lowercase name matching [a-z][a-z0-9-]{0,19} (e.g. acceptance, qa, production, or a scratch name)." >&2
    return 1
  fi
}

# Prints the GitHub Environments an environment's GCP variables belong to, one per line.
# Stages: acceptance, qa and production cover the stage's environment and one per flavor; any other name is a
# scratch environment: a GitHub Environment of that exact name. Flavors: "<architecture>-<language>" arguments after the name
github_environments_for() {
  local env="$1" flavor
  shift
  case "$env" in
    acceptance|qa)
      echo "$env"
      for flavor in "$@"; do echo "${flavor}-${env}"; done ;;
    production)
      echo "production"
      echo "production-release"
      for flavor in "$@"; do echo "${flavor}-production"; done ;;
    *) echo "$env" ;;
  esac
}

# Parses the scripts' arguments into AUTO_APPROVE (--yes, only when allow_yes is true) and ENVIRONMENT (--env <name> or --env=<name>)
parse_script_args() {
  local allow_yes="$1"
  shift
  AUTO_APPROVE=false
  ENVIRONMENT=""
  local saw_env=false
  while (( $# > 0 )); do
    case "$1" in
      --yes)
        if [[ "$allow_yes" != true ]]; then echo "❌ Unknown argument '$1'." >&2; return 1; fi
        AUTO_APPROVE=true ;;
      --env=*) ENVIRONMENT="${1#--env=}"; saw_env=true ;;
      --env)
        if (( $# < 2 )); then echo "❌ --env needs a name, e.g. --env qa." >&2; return 1; fi
        ENVIRONMENT="$2"
        saw_env=true
        shift ;;
      *) echo "❌ Unknown argument '$1' (expected $([[ "$allow_yes" == true ]] && echo "[--yes] ")[--env <name>])." >&2; return 1 ;;
    esac
    shift
  done
  # An empty name (--env "" or --env=, e.g. from an unset variable) must not fall back to the whole-system path
  if [[ "$saw_env" == true && -z "$ENVIRONMENT" ]]; then echo "❌ --env needs a non-empty name, e.g. --env qa." >&2; return 1; fi
  return 0
}

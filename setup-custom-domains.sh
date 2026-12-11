#!/usr/bin/env bash
set -euo pipefail

# Maps the permanent environments of the reference variant (multitier-typescript) to custom domains:
# acceptance (stub), E2E (real), QA and production. With sign-in, also maps the one Keycloak every
# variant and stage of the project shares (KEYCLOAK_DOMAIN; leave it unset for a system without Keycloak). Sets the repo variables the acceptance, QA and production stages
# read. Only the frontend is mapped; the backend stays on run.app (the frontend proxies /api to it).
#
# What a set variable does: the stage workflow passes it on, and the stage makes https://<domain> the
# URL its UI tests (acceptance) or smoke tests (QA, production) use, adds it to the backend's
# ALLOWED_ORIGINS and to the Keycloak frontend client's redirect URIs and web origins, and waits
# for it to serve after the deploy. Unset, everything stays on run.app. To opt out, delete the
# variable (gh variable delete QA_DOMAIN); the mappings can stay.
#
#   ACC_DOMAIN=<system>-acc.example.com E2E_DOMAIN=<system>-e2e.example.com \
#   QA_DOMAIN=<system>-qa.example.com PROD_DOMAIN=<system>.example.com \
#   KEYCLOAK_DOMAIN=<system>-auth.example.com ./setup-custom-domains.sh
#
# setup-gcp.sh calls this when any of the five is set; it can also run on its own.
# Any domain may be left unset to skip it. Idempotent: re-run it until all say "ready".
#
# Runs as you, not as the CI deployer: Cloud Run only maps a domain for a verified owner of it
# (Search Console), and the deployer service account isn't one. The mapping is made once and
# survives every redeploy, because each acceptance run deploys a new revision of the same service.
#
# Prerequisites (one-time, by the domain owner):
#   - the parent domain verified in Search Console for your gcloud account (gcloud domains list-user-verified)
#   - a CNAME <domain> -> ghs.googlehosted.com
#   - one cloud acceptance run of the reference variant (and a QA / production deploy for QA_DOMAIN /
#     PROD_DOMAIN), so the services to map exist; with sign-in, any variant's acceptance run creates Keycloak
#
# Setting KEYCLOAK_DOMAIN switches the token issuer of every realm on the next Keycloak deploy:
# users log in again once, and a backend rejects tokens until it is redeployed. So redeploy the
# acceptance and QA stages of every flavor straight away; a production deploy picks the new issuer up
# with its next release.
#
# The repo variable for a domain is set only once its mapping is Ready (certificate issued), so the
# stage never targets a domain that doesn't serve yet. Optional overrides: PROJECT_ID,
# REGION, SYSTEM (default: the GCP_PROJECT_ID, GCP_REGION and SYSTEM_NAME repo variables).
#
# GH_ENVS (optional, a newline-separated list of GitHub Environments): an environment in its own GCP project
# (setup-gcp.sh --env <env> passes the environment's GitHub Environments). KEYCLOAK_DOMAIN is then that project's
# Keycloak domain, and is set on each of these GitHub Environments (gh variable set KEYCLOAK_DOMAIN --env <name>),
# where it wins over the repo variable, which stays for the environments of the main project (MAIN_PROJECT_ID,
# default: the GCP_PROJECT_ID repo variable). ACC_DOMAIN, E2E_DOMAIN, QA_DOMAIN and PROD_DOMAIN stay repo variables.
# A domain is mapped in one project only: when PROJECT_ID is not the main project and the domain is still mapped
# there, the script stops and names the delete command for it (the domain stops serving until the new mapping's
# certificate is issued).
#
# REMAP=1 moves a domain that is mapped to another service (e.g. after the reference variant
# changed): it deletes that mapping and creates the new one. Google then issues a new certificate,
# so the domain doesn't serve for the 15-60 minutes that takes.

PROJECT_ID="${PROJECT_ID:-$(gh variable get GCP_PROJECT_ID)}"
REGION="${REGION:-$(gh variable get GCP_REGION)}"
SYSTEM="${SYSTEM:-$(gh variable get SYSTEM_NAME)}"
# The reference variant; its stage workflows read the *_DOMAIN variables.
FLAVOR=multitier-typescript
REMAP="${REMAP:-}"
GH_ENVS="${GH_ENVS:-}"
MAIN_PROJECT_ID="${MAIN_PROJECT_ID:-$(gh variable get GCP_PROJECT_ID 2> /dev/null || true)}"
PENDING=0

# Sets the GitHub variable $1 to $2: on each GitHub Environment of GH_ENVS for KEYCLOAK_DOMAIN when it is set,
# else on the repo
set_variable() {
  local var="$1" value="$2" gh_env
  if [[ "$var" == KEYCLOAK_DOMAIN && -n "$GH_ENVS" ]]; then
    while IFS= read -r gh_env <&3; do   # fd 3: gh must not read the list
      [[ -n "$gh_env" ]] || continue
      gh variable set "$var" --env "$gh_env" --body "$value"
    done 3<<< "$GH_ENVS"
    echo "     $var set on the GitHub Environments: ${GH_ENVS//$'\n'/, }"
  else
    gh variable set "$var" --body "$value"
  fi
}

# Stops when $1 is still mapped in the main project while this run maps it in another one: a domain maps in one
# project only, so the create would fail
check_not_mapped_elsewhere() {   # <domain> <variable>
  local domain="$1" var="$2" other
  [[ -n "$MAIN_PROJECT_ID" && "$MAIN_PROJECT_ID" != "$PROJECT_ID" ]] || return 0
  other=$(gcloud beta run domain-mappings describe --domain "$domain" --region "$REGION" --project "$MAIN_PROJECT_ID" \
    --format='value(spec.routeName)' 2> /dev/null || true)
  [[ -n "$other" ]] || return 0
  echo "  ❌ $domain is mapped in project $MAIN_PROJECT_ID (to $other), so it can't be mapped in $PROJECT_ID."
  echo "     Delete that mapping first (the domain stops serving until the new certificate is issued), then re-run this script:"
  echo "       gcloud beta run domain-mappings delete --domain $domain --region $REGION --project $MAIN_PROJECT_ID"
  if [[ "$var" == KEYCLOAK_DOMAIN ]]; then
    echo "     Or, while the main project's environments still sign in on it, give this environment a Keycloak domain of"
    echo "     its own: environments.<env>.auth-domain in cloud.yaml (terraform/README.md, \"Cloud settings\")."
  fi
  exit 1
}

# Service names must match _acceptance-stage.yml / _deploy-stage.yml (deploy-stack):
# <system>-<architecture>-<language>-<stack or stage>-frontend, and <system>-keycloak (deploy-keycloak)
ensure_mapping() {
  local var="$1" domain="$2" service="$3" workflow="$4" mapped ready
  if [[ -z "$domain" ]]; then
    echo "  (skipped $var: not set)"
    return 0
  fi
  if ! gcloud run services describe "$service" --region "$REGION" --project "$PROJECT_ID" --format='value(metadata.name)' &> /dev/null; then
    echo "  ⏳ $domain: service $service doesn't exist yet."
    echo "     Run it once (gh workflow run $workflow), then re-run this script."
    PENDING=1
    return 0
  fi
  mapped=$(gcloud beta run domain-mappings describe --domain "$domain" --region "$REGION" --project "$PROJECT_ID" \
    --format='value(spec.routeName)' 2> /dev/null || true)
  if [[ -z "$mapped" ]]; then
    check_not_mapped_elsewhere "$domain" "$var"
    echo "  Creating domain mapping $domain -> $service..."
    if ! gcloud beta run domain-mappings create --domain "$domain" --service "$service" \
        --region "$REGION" --project "$PROJECT_ID" --quiet > /dev/null; then
      echo "  ❌ Could not map $domain. If it is mapped in another project, delete that mapping first"
      echo "     (gcloud beta run domain-mappings delete --domain $domain --region $REGION --project <that project>)."
      echo "     Else Cloud Run needs you to be a verified owner of the domain:"
      echo "     verify its parent domain at https://search.google.com/search-console for $(gcloud config get-value account 2> /dev/null),"
      echo "     check with 'gcloud domains list-user-verified --project=$PROJECT_ID', then re-run this script."
      exit 1
    fi
  elif [[ "$mapped" != "$service" ]]; then
    if [[ "$REMAP" != 1 ]]; then
      echo "  ❌ $domain is already mapped to $mapped, not $service."
      echo "     Re-run with REMAP=1 to move it (it stops serving until the new certificate is issued)."
      exit 1
    fi
    echo "  Moving $domain from $mapped to $service..."
    gcloud beta run domain-mappings delete --domain "$domain" --region "$REGION" --project "$PROJECT_ID" --quiet > /dev/null
    gcloud beta run domain-mappings create --domain "$domain" --service "$service" \
      --region "$REGION" --project "$PROJECT_ID" --quiet > /dev/null
  fi
  ready=$(gcloud beta run domain-mappings describe --domain "$domain" --region "$REGION" --project "$PROJECT_ID" \
    --format=json 2> /dev/null | jq -r '.status.conditions[]? | select(.type == "Ready") | .status' || true)
  if [[ "$ready" == "True" ]]; then
    set_variable "$var" "$domain"
    echo "  ✅ $domain -> $service (ready); $var = $domain"
  else
    echo "  ⏳ $domain -> $service: certificate not issued yet (usually 15-60 min after the CNAME resolves)."
    echo "     DNS needed: $domain CNAME ghs.googlehosted.com. Re-run this script later to set $var."
    PENDING=1
  fi
}

echo "Mapping custom domains (Cloud Run domain mappings, project $PROJECT_ID, $REGION)..."
ensure_mapping ACC_DOMAIN "${ACC_DOMAIN:-}" "${SYSTEM}-${FLAVOR}-stub-frontend" "${FLAVOR}-acceptance-stage.yml"
ensure_mapping E2E_DOMAIN "${E2E_DOMAIN:-}" "${SYSTEM}-${FLAVOR}-real-frontend" "${FLAVOR}-acceptance-stage.yml"
ensure_mapping QA_DOMAIN "${QA_DOMAIN:-}" "${SYSTEM}-${FLAVOR}-qa-frontend" "${FLAVOR}-qa-stage.yml"
ensure_mapping PROD_DOMAIN "${PROD_DOMAIN:-}" "${SYSTEM}-${FLAVOR}-production-frontend" "${FLAVOR}-prod-stage.yml"
ensure_mapping KEYCLOAK_DOMAIN "${KEYCLOAK_DOMAIN:-}" "${SYSTEM}-keycloak" "${FLAVOR}-acceptance-stage.yml"
if (( PENDING )); then
  echo "  Not finished yet; re-run ./setup-custom-domains.sh (same variables) to complete it."
fi

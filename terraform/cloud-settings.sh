#!/usr/bin/env bash
# Sourced by setup-gcp.sh, teardown-gcp.sh and the cloud-settings and detect-keycloak actions: reads the
# system's cloud settings from cloud.yaml (repo root) with yq, so the scripts and the pipelines share one
# reader. Every key and its default: terraform/README.md, "Cloud settings (cloud.yaml)".
# Without cloud.yaml every setting takes its default, so a system that has none yet works as before.

# The file to read; the cloud-settings and detect-keycloak actions point it at their checkout. Else cloud.yaml in
# CLOUD_REPO_ROOT (the scripts run from a copy in another folder), else in the folder above this one.
CLOUD_SETTINGS_FILE="${CLOUD_SETTINGS_FILE:-$(cd "${CLOUD_REPO_ROOT:-$(dirname "${BASH_SOURCE[0]}")/..}" && pwd)/cloud.yaml}"

CS_DEFAULT_DB_PROVIDER=neon
# Database providers: each but none is terraform/<provider>.sh (contract: terraform/database.sh)
CS_DB_PROVIDERS="neon none"
CS_DEFAULT_DB_REGION=aws-us-east-2   # closest Neon region to us-central1
CS_DEFAULT_GCP_REGION=us-central1
CS_DEFAULT_KILL_SWITCH_AMOUNT=5
CS_DEFAULT_RUN_MEMORY=1Gi
CS_DEFAULT_RUN_CPU=1
CS_DEFAULT_RUN_MIN_INSTANCES=0   # cold everywhere: scale to zero, production too

# Errors and warnings in the form of the caller: GitHub annotations in a workflow, ❌/⚠️ in a terminal
cs_fail() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then echo "::error::$*" >&2; else echo "❌ $*" >&2; fi
  return 1
}
cs_warn() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then echo "::warning::$*" >&2; else echo "⚠️  $*" >&2; fi
}

# Prints the value at yq path $1, or nothing when it is unset (or there is no cloud.yaml)
cs_read() {
  [[ -f "$CLOUD_SETTINGS_FILE" ]] || return 0
  local v
  v=$(yq -r "($1) // \"\"" "$CLOUD_SETTINGS_FILE" | tr -d '\r') || return 1
  printf '%s' "$v"
}

# Fails unless every key of the map at yq path $1 (named $2 in errors) is one of the remaining arguments
cs_check_keys() {
  local path="$1" label="$2" kind key
  shift 2
  kind=$(yq -r "($path) | tag" "$CLOUD_SETTINGS_FILE" | tr -d '\r') || return 1
  case "$kind" in
    '!!null') return 0 ;;
    '!!map') ;;
    *) cs_fail "cloud.yaml: $label must be a map of settings, not '$kind'."; return 1 ;;
  esac
  while IFS= read -r key; do
    [[ -n "$key" ]] || continue
    [[ " $* " == *" $key "* ]] || { cs_fail "cloud.yaml: unknown key '$key' in $label (allowed: $*)."; return 1; }
  done < <(yq -r "($path) | keys | .[]" "$CLOUD_SETTINGS_FILE" | tr -d '\r')
}

# An environment's value at $2 (a yq path below the section, e.g. '["cloud-run"].memory'): the environment's
# own, else the defaults'
cs_env_value() {
  local v=""
  [[ -n "$1" ]] && v=$(cs_read ".environments[\"$1\"]$2")
  [[ -n "$v" ]] || v=$(cs_read ".defaults$2")
  printf '%s' "$v"
}

# The custom domain of environment $1 (acceptance, e2e, qa, production, ...), or nothing
cs_domain() { cs_read ".environments[\"$1\"].domain"; }

# The custom domain of the Keycloak that environment $1 signs in against: the environment's own auth-domain
# (an environment in its own GCP project runs its own Keycloak), else auth.domain (the Keycloak of the main
# project); nothing when neither is set. No environment: auth.domain.
cs_auth_domain() {
  local v=""
  [[ -n "${1:-}" ]] && v=$(cs_read ".environments[\"$1\"][\"auth-domain\"]")
  [[ -n "$v" ]] || v=$(cs_read '.auth.domain')
  printf '%s' "$v"
}

# Whether the system ships the Keycloak image (the sign-in detection when auth.provider is unset)
cs_dockerfile_has_keycloak() {
  if [[ -f "$(dirname "$CLOUD_SETTINGS_FILE")/docker/keycloak/Dockerfile" ]]; then echo true; else echo false; fi
}

# cloud_settings_load [<environment>]: validates cloud.yaml and sets the CS_* settings, an environment's
# values taken from its section over defaults (no environment: the defaults). Returns non-zero on an
# invalid file, with the reason on stderr.
cloud_settings_load() {
  local env="${1:-}" section
  CS_FILE_PRESENT=false
  if [[ -f "$CLOUD_SETTINGS_FILE" ]]; then
    CS_FILE_PRESENT=true
    if ! command -v yq &> /dev/null; then
      local install
      case "$(uname -s)" in
        MINGW* | MSYS* | CYGWIN*) install="winget install --id MikeFarah.yq, then reopen Git Bash" ;;
        Darwin) install="brew install yq" ;;
        *) install="see https://github.com/mikefarah/yq#install (the Go binary v4, not the Python yq)" ;;
      esac
      cs_fail "yq is needed to read $CLOUD_SETTINGS_FILE. Install it: $install. (GitHub's runners have it.)"
      return 1
    fi
    yq -r '.' "$CLOUD_SETTINGS_FILE" > /dev/null || { cs_fail "cloud.yaml is not valid YAML (see the error above)."; return 1; }
    cs_check_keys '.' 'the top level' system database auth defaults environments || return 1
    cs_check_keys '.database' 'database' provider region || return 1
    cs_check_keys '.auth' 'auth' provider domain || return 1
    cs_check_keys '.defaults' 'defaults' gcp-region kill-switch-amount cloud-run || return 1
    cs_check_keys '.defaults["cloud-run"]' 'defaults.cloud-run' memory cpu min-instances || return 1
    while IFS= read -r section; do
      [[ -n "$section" ]] || continue
      [[ "$section" =~ ^[a-z][a-z0-9-]{0,19}$ ]] || { cs_fail "cloud.yaml: '$section' under environments is not an environment name ([a-z][a-z0-9-]{0,19})."; return 1; }
      if [[ -n "$(cs_read ".environments[\"$section\"].database")$(cs_read ".environments[\"$section\"].auth")" ]]; then
        cs_fail "cloud.yaml: environments.$section sets database or auth, which are one per system: set them at the top level."
        return 1
      fi
      if [[ -n "$(cs_read ".environments[\"$section\"][\"kill-switch-amount\"]")" ]]; then
        cs_fail "cloud.yaml: environments.$section sets kill-switch-amount, which is one for every environment: set it under defaults."
        return 1
      fi
      if [[ "$section" == e2e ]]; then
        # e2e is the real stack of the acceptance stage, in the acceptance environment's project: only its domain is its
        # own (it signs in against the acceptance environment's Keycloak)
        cs_check_keys '.environments.e2e' 'environments.e2e (the acceptance stage'"'"'s real stack: only its domain is its own)' domain || return 1
      else
        cs_check_keys ".environments[\"$section\"]" "environments.$section" domain auth-domain gcp-region cloud-run || return 1
        cs_check_keys ".environments[\"$section\"][\"cloud-run\"]" "environments.$section.cloud-run" memory cpu min-instances || return 1
      fi
    done < <(yq -r '(.environments // {}) | keys | .[]' "$CLOUD_SETTINGS_FILE" | tr -d '\r')
  fi

  CS_SYSTEM=$(cs_read '.system')

  CS_DB_PROVIDER=$(cs_read '.database.provider')
  CS_DB_PROVIDER="${CS_DB_PROVIDER:-$CS_DEFAULT_DB_PROVIDER}"
  if [[ " $CS_DB_PROVIDERS " != *" $CS_DB_PROVIDER "* ]]; then
    cs_fail "cloud.yaml: database.provider '$CS_DB_PROVIDER' is not supported (supported: ${CS_DB_PROVIDERS// /, })."
    return 1
  fi
  CS_DB_REGION=$(cs_read '.database.region')
  CS_DB_REGION="${CS_DB_REGION:-$CS_DEFAULT_DB_REGION}"

  # Sign-in: auth.provider when set, which must match the Keycloak image; unset: detected from it
  CS_AUTH_PROVIDER=$(cs_read '.auth.provider')
  CS_AUTH_DOMAIN=$(cs_read '.auth.domain')
  local dockerfile_keycloak
  dockerfile_keycloak=$(cs_dockerfile_has_keycloak)
  case "$CS_AUTH_PROVIDER" in
    keycloak)
      [[ "$dockerfile_keycloak" == true ]] || { cs_fail "cloud.yaml: auth.provider is keycloak, but there is no docker/keycloak/Dockerfile: set auth.provider: none, or add the Keycloak image."; return 1; }
      CS_HAS_KEYCLOAK=true ;;
    none)
      [[ "$dockerfile_keycloak" == false ]] || { cs_fail "cloud.yaml: auth.provider is none, but docker/keycloak/Dockerfile exists: set auth.provider: keycloak, or remove the Keycloak image."; return 1; }
      CS_HAS_KEYCLOAK=false ;;
    "") CS_HAS_KEYCLOAK="$dockerfile_keycloak" ;;
    *) cs_fail "cloud.yaml: auth.provider '$CS_AUTH_PROVIDER' is not supported (supported: keycloak, none)."; return 1 ;;
  esac
  if [[ "$CS_HAS_KEYCLOAK" == true && "$CS_DB_PROVIDER" == none ]]; then
    cs_fail "cloud.yaml: database.provider is none, but the system has Keycloak, which keeps its realms in the system's database: set a database provider, or auth.provider: none."
    return 1
  fi
  if [[ -n "$CS_AUTH_DOMAIN" && "$CS_HAS_KEYCLOAK" != true ]]; then
    cs_fail "cloud.yaml: auth.domain is set, but the system has no Keycloak: remove auth.domain."
    return 1
  fi
  if [[ "$CS_HAS_KEYCLOAK" != true && -n "$(yq -r '(.environments // {}) | to_entries | .[] | .value["auth-domain"] // ""' "$CLOUD_SETTINGS_FILE" 2> /dev/null | tr -d '\r')" ]]; then
    cs_fail "cloud.yaml: an environment sets auth-domain, but the system has no Keycloak: remove it."
    return 1
  fi

  CS_KILL_SWITCH_AMOUNT=$(cs_read '.defaults["kill-switch-amount"]')
  CS_KILL_SWITCH_AMOUNT="${CS_KILL_SWITCH_AMOUNT:-$CS_DEFAULT_KILL_SWITCH_AMOUNT}"
  CS_GCP_REGION=$(cs_env_value "$env" '["gcp-region"]')
  CS_GCP_REGION="${CS_GCP_REGION:-$CS_DEFAULT_GCP_REGION}"
  CS_RUN_MEMORY=$(cs_env_value "$env" '["cloud-run"].memory')
  CS_RUN_MEMORY="${CS_RUN_MEMORY:-$CS_DEFAULT_RUN_MEMORY}"
  CS_RUN_CPU=$(cs_env_value "$env" '["cloud-run"].cpu')
  CS_RUN_CPU="${CS_RUN_CPU:-$CS_DEFAULT_RUN_CPU}"
  CS_RUN_MIN_INSTANCES=$(cs_env_value "$env" '["cloud-run"]["min-instances"]')
  CS_RUN_MIN_INSTANCES="${CS_RUN_MIN_INSTANCES:-$CS_DEFAULT_RUN_MIN_INSTANCES}"

  [[ "$CS_KILL_SWITCH_AMOUNT" =~ ^[1-9][0-9]*$ ]] || { cs_fail "cloud.yaml: defaults.kill-switch-amount must be a whole number, not '$CS_KILL_SWITCH_AMOUNT'."; return 1; }
  [[ "$CS_GCP_REGION" =~ ^[a-z]+-[a-z]+[0-9]+$ ]] || { cs_fail "cloud.yaml: gcp-region '$CS_GCP_REGION' is not a GCP region (e.g. us-central1)."; return 1; }
  [[ "$CS_RUN_MEMORY" =~ ^[0-9]+(Mi|Gi)$ ]] || { cs_fail "cloud.yaml: cloud-run.memory '$CS_RUN_MEMORY' is not a Cloud Run memory size (e.g. 512Mi, 1Gi)."; return 1; }
  [[ "$CS_RUN_CPU" =~ ^([0-9]+(\.[0-9]+)?|[0-9]+m)$ ]] || { cs_fail "cloud.yaml: cloud-run.cpu '$CS_RUN_CPU' is not a Cloud Run CPU (e.g. 1, 2, 500m)."; return 1; }
  [[ "$CS_RUN_MIN_INSTANCES" =~ ^[0-9]+$ ]] || { cs_fail "cloud.yaml: cloud-run.min-instances must be a whole number, not '$CS_RUN_MIN_INSTANCES'."; return 1; }
  local domain
  for domain in "$CS_AUTH_DOMAIN" $(yq -r '(.environments // {}) | to_entries | .[] | (.value.domain // ""), (.value["auth-domain"] // "")' "$CLOUD_SETTINGS_FILE" 2> /dev/null | tr -d '\r'); do
    [[ -z "$domain" || "$domain" =~ ^[a-z0-9.-]+$ ]] || { cs_fail "cloud.yaml: '$domain' is not a domain."; return 1; }
  done
}

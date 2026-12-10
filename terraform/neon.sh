#!/usr/bin/env bash
# Sourced by setup-gcp.sh / teardown-gcp.sh (through terraform/database.sh) — Neon Postgres via neonctl: the neon
# database provider (database.provider: neon in cloud.yaml); its db_* functions at the end follow the contract in
# terraform/database.sh.
# .devcontainer/post-create.sh sources it too, so NEONCTL_VERSION is the one pin for neonctl.
#
# One Neon project per system, named after it (so setup and teardown find the same one from any machine);
# credentials go from neonctl straight into Secret Manager, never through Terraform state.

NEONCTL_VERSION=8.13.2
NEON_REGION="${CS_DB_REGION:-aws-us-east-2}"   # database.region in cloud.yaml; default: closest Neon region to us-central1
NEON_ROLE=neondb_owner
NEON_ORG_ARGS=()

# Pinned neonctl; npx fallback, so no global install is needed
neon_cli() {
  if command -v neonctl &> /dev/null; then
    neonctl "$@" --no-analytics
  else
    npx -y "neonctl@${NEONCTL_VERSION}" "$@" --no-analytics
  fi
}

# neonctl list commands print either a bare array or {<key>: [...]}; normalize to an array
neon_items() { jq -c --arg k "$1" 'if type == "array" then . else (.[$k] // []) end'; }

# Prerequisite check; prints ✅/❌ like the other checks, returns non-zero on ❌
neon_check_auth() {
  if ! command -v neonctl &> /dev/null && ! command -v npx &> /dev/null; then
    echo "❌ neonctl not found (and no npx to run it). Install Node.js, or: npm i -g neonctl@${NEONCTL_VERSION}"
    return 1
  fi
  local me
  if ! me=$(neon_cli me -o json 2> /dev/null); then
    echo "❌ Not authenticated to Neon. Run: npx -y neonctl@${NEONCTL_VERSION} login"
    echo "    (or export NEON_API_KEY=<key> from Neon console → Account settings → API keys; no account yet: https://console.neon.tech)"
    return 1
  fi
  echo "  ✅ Neon authenticated as: $(jq -r '.email // .login // .name // "unknown"' <<< "$me" 2> /dev/null || echo unknown)"
}

# Sets NEON_ORG_ARGS from NEON_ORG_ID, or the account's only org; fails if there are several to choose from
neon_resolve_org() {
  local orgs
  if [[ -n "${NEON_ORG_ID:-}" ]]; then
    NEON_ORG_ARGS=(--org-id "$NEON_ORG_ID")
    return 0
  fi
  orgs=$(neon_cli orgs list -o json 2> /dev/null | neon_items organizations) || orgs="[]"
  if [[ "$(jq length <<< "$orgs")" -eq 1 ]]; then
    NEON_ORG_ARGS=(--org-id "$(jq -r '.[0].id' <<< "$orgs")")
  elif [[ "$(jq length <<< "$orgs")" -gt 1 ]]; then
    echo "❌ Your Neon account has several organizations. Pick one and re-run:"
    jq -r --arg cmd "$(basename "$0")" '.[] | "     NEON_ORG_ID=\(.id) ./\($cmd)    # \(.name)"' <<< "$orgs"
    return 1
  fi
}

# Prints the ID of the Neon project named $1, or nothing if none; fails if several share the name
neon_find_project() {
  local matches
  matches=$(neon_cli projects list ${NEON_ORG_ARGS[@]+"${NEON_ORG_ARGS[@]}"} -o json | neon_items projects \
    | jq -c --arg n "$1" '[.[] | select(.name == $n)]')
  if [[ "$(jq length <<< "$matches")" -gt 1 ]]; then
    echo "❌ Several Neon projects are named '$1'; delete or rename the extras and re-run." >&2
    return 1
  fi
  jq -r '.[0].id // empty' <<< "$matches"
}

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

# --- Database provider contract (terraform/database.sh) ---

db_check_auth() { neon_check_auth; }

db_provision() {
  ensure_neon
  if secret_has_version "$SYSTEM-db"; then
    echo "  ✅ Neon credentials already stored ($SYSTEM-db)"
  else
    read_neon_credentials
    echo -n "$db_json" | gcloud secrets versions add "$SYSTEM-db" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
    echo "  ✅ Stored $SYSTEM-db"
  fi
}

# Sets NEON_PROJECT_ID too
db_find() {
  neon_resolve_org || return 1
  NEON_PROJECT_ID=$(neon_find_project "$SYSTEM") || return 1
  DB_TEARDOWN="${NEON_PROJECT_ID:+Neon project '$SYSTEM' ($NEON_PROJECT_ID) and ALL its databases}"
}

db_delete() {
  neon_cli projects delete "$NEON_PROJECT_ID" > /dev/null
  echo "  ✅ Neon project $NEON_PROJECT_ID deleted"
}

#!/usr/bin/env bash
# Sourced by setup-gcp.sh / teardown-gcp.sh (through terraform/database.sh) — Neon Postgres via neonctl: the neon
# database provider (database.provider: neon in cloud.yaml); its db_* functions at the end follow the contract in
# terraform/database.sh.
# .devcontainer/post-create.sh sources it too, so NEONCTL_VERSION is the one pin for neonctl.
#
# One Neon project per system, named after it (so setup and teardown find the same one from any machine);
# credentials go from neonctl straight into Secret Manager, never through Terraform state.
#
# Per-environment role (setup-gcp.sh --env acceptance|qa|production): that environment gets its own Neon role,
# <system>_<env>, which owns only that environment's databases (acceptance: _real and _stub; qa: _qa; production:
# _production; with sign-in its own Keycloak database: <system>_keycloak_acceptance, <system>_keycloak_qa, or the
# existing <system>_keycloak for production). CONNECT on them is revoked from PUBLIC, the shared role and
# neon_superuser (every role neonctl creates is a member of it), and the environment project's <system>-db secret holds
# that role's credentials. Existing databases (and their tables, sequences, views, functions, types and schemas) change
# owner through psql, which neonctl can't do. Without --env, or with another environment name, nothing changes: the
# shared role owns every database.
#
# Teardown (teardown-gcp.sh --env acceptance|qa|production): drops that environment's role and the databases it owns
# (neonctl, no psql); the Neon project, the shared role and the other environments' roles and databases stay.
# Without --env the whole Neon project is deleted.

NEONCTL_VERSION=8.13.2
NEON_REGION="${CS_DB_REGION:-aws-us-east-2}"   # database.region in cloud.yaml; default: closest Neon region to us-central1
NEON_ROLE=neondb_owner
NEON_ORG_ARGS=()

# Pinned neonctl; npx fallback, so no global install is needed
# stdin is /dev/null: neonctl (Node) must not read the terminal or a loop's input (a stray line there aborted a prompt)
neon_cli() {
  if command -v neonctl &> /dev/null; then
    neonctl "$@" --no-analytics < /dev/null
  else
    npx -y "neonctl@${NEONCTL_VERSION}" "$@" --no-analytics < /dev/null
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
  # The per-environment role's ownership changes and revokes are SQL, which neonctl can't run
  # (teardown sets DB_NEEDS_PSQL=false: dropping the role and its databases is neonctl only)
  if neon_has_env_role && [[ "${DB_NEEDS_PSQL:-true}" == true ]] && ! command -v psql &> /dev/null; then
    echo "❌ psql not found: --env $ENVIRONMENT gives the environment its own database role, set up through psql."
    echo "    Install the PostgreSQL client (Windows: winget install PostgreSQL.PostgreSQL; macOS: brew install libpq; Debian/Ubuntu: apt install postgresql-client)"
    return 1
  fi
}

# True when this run sets up an environment that gets its own role (see the header)
neon_has_env_role() { [[ "${ENVIRONMENT:-}" == acceptance || "${ENVIRONMENT:-}" == qa || "${ENVIRONMENT:-}" == production ]]; }

# The role that owns this run's databases and whose credentials go into <system>-db
neon_owner_role() {
  if neon_has_env_role; then echo "${DB_PREFIX}_${ENVIRONMENT}"; else echo "$NEON_ROLE"; fi
}

# Keycloak's database of this run's environment
neon_keycloak_database() {
  case "${ENVIRONMENT:-}" in
    acceptance|qa) echo "${DB_PREFIX}_keycloak_${ENVIRONMENT}" ;;
    *) echo "${DB_PREFIX}_keycloak" ;;
  esac
}

# The databases this run creates, one per line: the environment's own with a per-environment role, else all of them.
# Acceptance has a real and a stub stack per flavor; QA and production one each. Legacy suites run on Docker Compose
# only, so they need no databases here. Only the selected flavors (FLAVORS) get theirs.
neon_databases() {
  local flavor prefix
  for flavor in "${SELECTED_FLAVORS[@]}"; do
    prefix="${DB_PREFIX}_${flavor//-/_}"
    case "${ENVIRONMENT:-}" in
      acceptance) printf '%s\n' "${prefix}_real" "${prefix}_stub" ;;
      qa) echo "${prefix}_qa" ;;
      production) echo "${prefix}_production" ;;
      *) printf '%s\n' "${prefix}"_{real,stub,qa,production} ;;
    esac
  done
  if [[ "$KEYCLOAK" == true ]]; then neon_keycloak_database; fi
}

# Prints the direct (non-pooler) connection string of role $1 to database $2
neon_connection_string() {
  neon_cli connection-string --project-id "$NEON_PROJECT_ID" --role-name "$1" --database-name "$2" \
    | grep -E '^postgres(ql)?://' | tail -1
}

# neon_psql <connection string> <psql options>...: the connection string goes last, because psql on Windows stops reading
# options at the first other argument (no reordering), so options after it were ignored and psql waited at its prompt
neon_psql() { psql -X -q -A -t -v ON_ERROR_STOP=1 "${@:2}" "$1"; }

# Gives database $1 to role $2, the environment's own, and closes it to every other role. Re-runnable: a database
# the role already owns only gets the revokes again.
neon_restrict_database() {
  local db="$1" role="$2" role_conn owner_conn owner
  [[ "$db" =~ ^[a-z0-9_]+$ && "$role" =~ ^[a-z0-9_]+$ ]] || { echo "❌ Unexpected database or role name: $db, $role" >&2; exit 1; }
  role_conn=$(neon_connection_string "$role" "$db")
  [[ -n "$role_conn" ]] || { echo "❌ Could not read the Neon connection string of role $role for $db." >&2; exit 1; }
  # Before the move the role connects through PUBLIC's CONNECT, after it as the owner
  if ! owner=$(neon_psql "$role_conn" -c "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = current_database()"); then
    echo "❌ Role $role can't connect to $db; see the error above." >&2
    exit 1
  fi
  if [[ "$owner" == "$NEON_ROLE" ]]; then
    owner_conn=$(neon_connection_string "$NEON_ROLE" "$db")
    [[ -n "$owner_conn" ]] || { echo "❌ Could not read the Neon connection string of role $NEON_ROLE for $db." >&2; exit 1; }
    # One transaction: the shared role joins the new role only for the move (ALTER ... OWNER needs that membership),
    # gives it the database and every object it owns there (not REASSIGN OWNED, which would also move the shared
    # role's other databases), then leaves it again.
    neon_psql "$owner_conn" --single-transaction -f - <<SQL
GRANT "$role" TO "$NEON_ROLE";
ALTER DATABASE "$db" OWNER TO "$role";
DO \$\$
DECLARE r record;
BEGIN
  FOR r IN SELECT nspname FROM pg_namespace
           WHERE nspowner = '$NEON_ROLE'::regrole AND nspname NOT LIKE 'pg\\_%' AND nspname <> 'information_schema' LOOP
    EXECUTE format('ALTER SCHEMA %I OWNER TO %I', r.nspname, '$role');
  END LOOP;
  -- Tables, views, materialized views, foreign tables and the sequences no table owns (a table's own follow it)
  FOR r IN SELECT c.oid, c.relkind, n.nspname, c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
           WHERE c.relowner = '$NEON_ROLE'::regrole AND c.relkind IN ('r', 'p', 'v', 'm', 'f', 'S')
             AND n.nspname NOT LIKE 'pg\\_%' AND n.nspname <> 'information_schema'
             AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.classid = 'pg_class'::regclass AND d.objid = c.oid
                             AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')) LOOP
    EXECUTE format('ALTER %s %I.%I OWNER TO %I',
      CASE r.relkind WHEN 'v' THEN 'VIEW' WHEN 'm' THEN 'MATERIALIZED VIEW' WHEN 'f' THEN 'FOREIGN TABLE'
                     WHEN 'S' THEN 'SEQUENCE' ELSE 'TABLE' END, r.nspname, r.relname, '$role');
  END LOOP;
  FOR r IN SELECT p.oid FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
           WHERE p.proowner = '$NEON_ROLE'::regrole AND n.nspname NOT LIKE 'pg\\_%' AND n.nspname <> 'information_schema'
             AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.classid = 'pg_proc'::regclass AND d.objid = p.oid AND d.deptype = 'e') LOOP
    EXECUTE format('ALTER ROUTINE %s OWNER TO %I', r.oid::regprocedure, '$role');
  END LOOP;
  -- Enums, domains, ranges and standalone composite types (a table's row type follows the table)
  FOR r IN SELECT t.oid FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
           WHERE t.typowner = '$NEON_ROLE'::regrole AND t.typtype IN ('e', 'd', 'r', 'm', 'c')
             AND (t.typtype <> 'c' OR (SELECT c.relkind FROM pg_class c WHERE c.oid = t.typrelid) = 'c')
             AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.classid = 'pg_type'::regclass AND d.objid = t.oid AND d.deptype = 'i')
             AND n.nspname NOT LIKE 'pg\\_%' AND n.nspname <> 'information_schema' LOOP
    EXECUTE format('ALTER TYPE %s OWNER TO %I', r.oid::regtype, '$role');
  END LOOP;
END
\$\$;
REVOKE "$role" FROM "$NEON_ROLE";
SQL
    echo "  ✅ Database $db now owned by $role"
  elif [[ "$owner" != "$role" ]]; then
    echo "❌ Database $db is owned by $owner, expected $role or $NEON_ROLE; give it to one of them and re-run." >&2
    exit 1
  fi
  # As the owner: the grants all carry its name since the move, so it can revoke them
  neon_psql "$role_conn" --single-transaction -f - <<SQL
REVOKE CONNECT ON DATABASE "$db" FROM PUBLIC;
REVOKE CONNECT ON DATABASE "$db" FROM "$NEON_ROLE";
REVOKE CONNECT ON DATABASE "$db" FROM neon_superuser;
SQL
  echo "  ✅ Database $db: only $role can connect"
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

# Neon: one project named after the system, one database per stack (+ Keycloak's), owned by the default role, or with
# --env acceptance|qa|production by that environment's own role (see the header).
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

  local owner roles
  owner=$(neon_owner_role)
  if neon_has_env_role; then
    roles=$(neon_cli roles list --project-id "$NEON_PROJECT_ID" -o json | neon_items roles | jq -r '.[].name')
    if grep -qx "$owner" <<< "$roles"; then
      echo "  ✅ Role $owner exists"
    else
      neon_cli roles create --project-id "$NEON_PROJECT_ID" --name "$owner" -o json > /dev/null
      echo "  ✅ Created role $owner"
    fi
  fi

  local existing db dbs
  existing=$(neon_cli databases list --project-id "$NEON_PROJECT_ID" -o json | neon_items databases | jq -r '.[].name')
  dbs=()
  while IFS= read -r db; do dbs+=("$db"); done < <(neon_databases)
  for db in "${dbs[@]}"; do
    if grep -qx "$db" <<< "$existing"; then
      echo "  ✅ Database $db exists"
    else
      neon_cli databases create --project-id "$NEON_PROJECT_ID" --name "$db" --owner-name "$owner" -o json > /dev/null
      echo "  ✅ Created database $db"
    fi
    if neon_has_env_role; then neon_restrict_database "$db" "$owner"; fi
  done
}

# Sets db_json ({host, port, user, password}, plus keycloak_database with a per-environment role) for the direct
# (non-pooler) endpoint
read_neon_credentials() {
  # Direct endpoint (Flyway and Keycloak need session features the pooler lacks); parse with node so
  # percent-encoded password characters are decoded. Host, user and password are the same for every
  # database the role reaches, so any one of them serves.
  local conn first_db
  first_db=$(neon_databases | head -1)
  conn=$(neon_connection_string "$(neon_owner_role)" "$first_db")
  if [[ -z "$conn" ]]; then
    echo "❌ Could not read the Neon connection string for project $NEON_PROJECT_ID."
    exit 1
  fi
  db_json=$(node -e 'const u = new URL(process.argv[1]); console.log(JSON.stringify({host: u.hostname, port: u.port || "5432",
    user: decodeURIComponent(u.username), password: decodeURIComponent(u.password)}))' "$conn")
  # deploy-keycloak reads the environment's Keycloak database from here (default: <system>_keycloak)
  if neon_has_env_role; then
    db_json=$(jq -c --arg kc "$(neon_keycloak_database)" '. + {keycloak_database: $kc}' <<< "$db_json")
  fi
}

# --- Database provider contract (terraform/database.sh) ---

db_check_auth() { neon_check_auth; }

db_provision() {
  ensure_neon
  local stored="" owner
  owner=$(neon_owner_role)
  if secret_has_version "$SYSTEM-db"; then
    stored=$(gcloud secrets versions access latest --secret="$SYSTEM-db" --project="$PROJECT_ID")
  fi
  if [[ -n "$stored" ]] && { ! neon_has_env_role || [[ "$(jq -r '.user // empty' <<< "$stored")" == "$owner" &&
      "$(jq -r '.keycloak_database // empty' <<< "$stored")" == "$(neon_keycloak_database)" ]]; }; then
    echo "  ✅ Neon credentials already stored ($SYSTEM-db)"
  else
    # A per-environment role replaces the shared role's credentials of an environment set up before it
    [[ -z "$stored" ]] || echo "  Replacing $SYSTEM-db (role $(jq -r '.user // "unknown"' <<< "$stored")) with role $owner's credentials"
    read_neon_credentials
    echo -n "$db_json" | gcloud secrets versions add "$SYSTEM-db" --data-file=- --project="$PROJECT_ID" --quiet > /dev/null
    echo "  ✅ Stored $SYSTEM-db (role $owner)"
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

# Teardown --env: the environment's own role and the databases it would have been given that exist now. Sets
# NEON_PROJECT_ID, NEON_ENV_ROLE (empty: no such role) and NEON_ENV_DATABASES. A scratch environment (any name but
# acceptance, qa, production) has no role of its own and shares every database: nothing to delete.
db_find_env() {
  DB_TEARDOWN=""
  NEON_ENV_ROLE=""
  NEON_ENV_DATABASES=()
  neon_has_env_role || return 0
  neon_resolve_org || return 1
  NEON_PROJECT_ID=$(neon_find_project "$SYSTEM") || return 1
  [[ -n "$NEON_PROJECT_ID" ]] || return 0
  local role roles existing db
  role=$(neon_owner_role)
  # Never the shared role: it owns the other environments' databases
  [[ "$role" =~ ^[a-z0-9_]+$ && "$role" != "$NEON_ROLE" ]] || { echo "❌ Unexpected Neon role name: $role" >&2; return 1; }
  roles=$(neon_cli roles list --project-id "$NEON_PROJECT_ID" -o json | neon_items roles | jq -r '.[].name') || return 1
  existing=$(neon_cli databases list --project-id "$NEON_PROJECT_ID" -o json | neon_items databases | jq -r '.[].name') || return 1
  if grep -qx "$role" <<< "$roles"; then NEON_ENV_ROLE="$role"; fi
  while IFS= read -r db; do
    [[ -n "$db" ]] || continue
    if grep -qx "$db" <<< "$existing"; then
      [[ "$db" =~ ^[a-z0-9_]+$ ]] || { echo "❌ Unexpected database name: $db" >&2; return 1; }
      NEON_ENV_DATABASES+=("$db")
    fi
  done < <(neon_databases)
  local parts=()
  (( ${#NEON_ENV_DATABASES[@]} == 0 )) || parts+=("Neon databases ${NEON_ENV_DATABASES[*]}")
  [[ -z "$NEON_ENV_ROLE" ]] || parts+=("Neon role '$NEON_ENV_ROLE'")
  if (( ${#parts[@]} > 0 )); then
    DB_TEARDOWN="${parts[0]}${parts[1]:+ and ${parts[1]}} (project '$SYSTEM' ($NEON_PROJECT_ID) stays)"
  fi
}

# Databases first (the role owns them), then the role
db_delete_env() {
  local db
  for db in ${NEON_ENV_DATABASES[@]+"${NEON_ENV_DATABASES[@]}"}; do
    neon_cli databases delete "$db" --project-id "$NEON_PROJECT_ID" > /dev/null
    echo "  ✅ Neon database $db deleted"
  done
  if [[ -n "$NEON_ENV_ROLE" ]]; then
    neon_cli roles delete "$NEON_ENV_ROLE" --project-id "$NEON_PROJECT_ID" > /dev/null
    echo "  ✅ Neon role $NEON_ENV_ROLE deleted"
  fi
}

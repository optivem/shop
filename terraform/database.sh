#!/usr/bin/env bash
# Sourced by setup-gcp.sh / teardown-gcp.sh after cloud-settings.sh: loads the database provider named by
# database.provider in cloud.yaml (CS_DB_PROVIDER). Adding a provider means one new file, terraform/<provider>.sh,
# and its name in CS_DB_PROVIDERS (cloud-settings.sh); the scripts call only these functions:
#
#   db_check_auth   prerequisite check (CLI installed, logged in); prints ✅/❌ like the other checks, non-zero on ❌
#   db_provision    setup: creates the system's databases (one per stack, see setup-gcp.sh) and stores their
#                   credentials, {host, port, user, password}, in the <system>-db secret of $PROJECT_ID; re-runnable.
#                   An optional keycloak_database names the environment's Keycloak database (default
#                   <system>_keycloak; the deploy-keycloak action reads it).
#                   Reads SYSTEM, DB_PREFIX, SELECTED_FLAVORS, KEYCLOAK, ENVIRONMENT, PROJECT_ID and secret_has_version.
#   db_find         teardown: sets DB_TEARDOWN to what db_delete would delete (empty: nothing); reads SYSTEM
#   db_delete       teardown: deletes it
#   db_find_env     teardown --env <name>: sets DB_TEARDOWN to what db_delete_env would delete, the environment's own
#                   role and databases (empty: nothing; the shared project and the other environments are never touched);
#                   reads SYSTEM, DB_PREFIX, ENVIRONMENT, KEYCLOAK and SELECTED_FLAVORS
#   db_delete_env   teardown --env: deletes it
#
# none: no databases, no <system>-db secret (Terraform skips it with database_provider=none), nothing to delete.

db_load_provider() {
  case "$1" in
    none)
      db_check_auth() { echo "  ✅ Database: none (database.provider in cloud.yaml)"; }
      db_provision() { echo "  (skipped: database.provider is none: no databases, no $SYSTEM-db secret)"; }
      db_find() { DB_TEARDOWN=""; }
      db_delete() { :; }
      db_find_env() { DB_TEARDOWN=""; }
      db_delete_env() { :; }
      ;;
    *)
      # shellcheck source=/dev/null
      source "$(dirname "${BASH_SOURCE[0]}")/$1.sh"
      ;;
  esac
}

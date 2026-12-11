#!/usr/bin/env bash
# Tests require_secret_versions (terraform/secrets-check.sh). Run: bash terraform/secrets-check.test.sh   (exit 0 = all passed)
# gcloud is replaced by a function: the secrets named in HAVE_VERSIONS have a version, any other has none.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=terraform/secrets-check.sh
source ./secrets-check.sh

PROJECT_ID=test-project
gcloud() {  # gcloud secrets versions list <secret> ...
  local s="$4"
  [[ " $HAVE_VERSIONS " == *" $s "* ]] && echo "1"
  return 0
}

FAILED=0
check() {  # check <name> <expected> <actual>
  if [[ "$2" == "$3" ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected [$2], got [$3]"; FAILED=1; fi
}

echo "require_secret_versions (terraform/secrets-check.sh)"

HAVE_VERSIONS="shop-db shop-keycloak-admin-password"
rc=0; out=$(require_secret_versions shop-db shop-keycloak-admin-password 2>&1) || rc=$?
check "all secrets have a version: succeeds" 0 "$rc"

rc=0; out=$(require_secret_versions shop-db shop-monolith-client-secret 2>&1) || rc=$?
check "a secret without a version: fails" 1 "$rc"
check "the error names the empty secret" 1 "$(grep -c "Secret shop-monolith-client-secret has no version" <<< "$out")"
check "the secret with a version is not reported" 0 "$(grep -c "shop-db has no version" <<< "$out" || true)"

HAVE_VERSIONS=""
rc=0; out=$(require_secret_versions shop-db shop-keycloak-admin-password 2>&1) || rc=$?
check "all empty: fails" 1 "$rc"
check "all empty: both named" 2 "$(grep -c "has no version" <<< "$out")"

if (( FAILED )); then echo "❌ require_secret_versions: some tests failed"; exit 1; fi
echo "✅ require_secret_versions: all tests passed"

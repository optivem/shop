#!/usr/bin/env bash
# Tests scripts/sync-shared-compose-tags.sh on throwaway copies of the repo's own files, and checks each result with
# the tag check of compose-drift.yml itself. Needs yq. Run: bash scripts/sync-shared-compose-tags.test.sh   (exit 0 = all passed)
set -euo pipefail
cd "$(dirname "$0")/.."
SYNC="$PWD/scripts/sync-shared-compose-tags.sh"
WORK=$(mktemp -d)
trap 'rm -rf "${WORK:?}"' EXIT
FAILED=0
DB=system/db/Dockerfile KC=docker/keycloak/Dockerfile WM=external-systems/stubs/Dockerfile
COMPOSE=docker/shared/compose.yml
DIGEST="sha256:$(printf 'a%.0s' {1..64})"

yq '.jobs.image-tags-match-dockerfiles.steps[] | select(.name == "Assert flyway*") | .run' \
  .github/workflows/compose-drift.yml > "$WORK/drift.sh"
grep -q 'check flyway/flyway' "$WORK/drift.sh" || { echo "❌ compose-drift.yml's tag check was not found"; exit 1; }

ok() { echo "  ✅ $1"; }
bad() { echo "  ❌ $1"; FAILED=1; }
# fresh [no-keycloak]: a new copy in $T whose tags all match
fresh() {
  T=$(mktemp -d "$WORK/repo.XXXXXX")
  mkdir -p "$T/system/db" "$T/external-systems/stubs" "$T/docker/keycloak"
  (find docker -type f -name 'docker-compose.*.yml'; echo "$COMPOSE") | while IFS= read -r f; do
    mkdir -p "$T/${f%/*}"; cp "$f" "$T/$f"
  done
  cp "$DB" "$T/$DB"; cp "$WM" "$T/$WM"
  [[ "${1:-}" == no-keycloak ]] || cp "$KC" "$T/$KC"
  bash "$SYNC" "$T" > /dev/null
}
drift() { (cd "$T" && HAS_KEYCLOAK="${1:-true}" bash "$WORK/drift.sh") > /dev/null 2>&1; }
bump() { sed -i -E "s|^FROM $2:[^ ]+|FROM $2:$3@$DIGEST|" "$T/$1"; }

# bump_case <Dockerfile> <image repo> <new tag>: compose-drift fails on the bump alone and passes after the sync
bump_case() {
  fresh; cp "$T/$COMPOSE" "$WORK/before"; bump "$1" "$2" "$3"
  if drift; then bad "$2: compose-drift should fail on the Dockerfile bump alone"; return; fi
  bash "$SYNC" "$T" > /dev/null || { bad "$2: the sync failed"; return; }
  if drift && grep -qE "^    image: $2:$3\$" "$T/$COMPOSE" && [[ $(diff "$WORK/before" "$T/$COMPOSE" | grep -c '^>') == 1 ]]
  then ok "$2 follows its Dockerfile to $3, and compose-drift passes"
  else bad "$2: compose-drift fails after the sync, or more than the one tag changed"; fi
}

# fail_case <name> <expected message part>: the sync fails and leaves the compose file unchanged
fail_case() {
  local out rc=0
  cp "$T/$COMPOSE" "$WORK/before"
  out=$(bash "$SYNC" "$T" 2>&1) || rc=$?
  if (( rc == 1 )) && [[ "$out" == *"$2"* ]] && cmp -s "$WORK/before" "$T/$COMPOSE"; then ok "$1"
  else bad "$1: got rc=$rc [$out]"; fi
}

echo "sync-shared-compose-tags"
bump_case "$DB" flyway/flyway 99.1.0-alpine
bump_case "$KC" quay.io/keycloak/keycloak 99.2.0-1
bump_case "$WM" wiremock/wiremock 99.3.0-2

fresh; out=$(bash "$SYNC" "$T")
if [[ "$out" == *"already matches."* ]]; then ok "equal tags change nothing"; else bad "equal tags: [$out]"; fi

fresh no-keycloak; bump "$DB" flyway/flyway 99.1.0-alpine
if bash "$SYNC" "$T" > /dev/null && drift false; then ok "without Keycloak the other images still sync"; else bad "without Keycloak"; fi

# The flyway bump comes first, so this also shows that nothing is written when a later image fails.
fresh; bump "$DB" flyway/flyway 99.1.0-alpine; echo "FROM quay.io/keycloak/keycloak:1.0" >> "$T/$KC"
fail_case "FROM lines of one image that disagree fail" "different quay.io/keycloak/keycloak tags"
fresh; echo "FROM flyway/flyway@$DIGEST" > "$T/$DB"
fail_case "a digest without a tag fails" "Cannot read the flyway/flyway tag"
fresh; echo 'FROM flyway/flyway:1|e id' > "$T/$DB"
fail_case "a tag with unexpected characters fails" "Cannot read the flyway/flyway tag"
fresh; echo 'FROM alpine:3' > "$T/$DB"
fail_case "a Dockerfile without the image fails" "No 'FROM flyway/flyway:<tag>'"
fresh; sed -i 's|image: wiremock/wiremock:|image: other/wiremock:|' "$T/$COMPOSE"
fail_case "a compose file without the image fails" "uses wiremock/wiremock"

if (( FAILED )); then echo "❌ sync-shared-compose-tags: some tests failed"; exit 1; fi
echo "✅ sync-shared-compose-tags: all tests passed"

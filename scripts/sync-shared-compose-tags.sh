#!/usr/bin/env bash
# Sets the flyway, keycloak and wiremock tags in docker/shared/compose.yml to the tags of their Dockerfile FROM lines.
# Run: bash scripts/sync-shared-compose-tags.sh [repo root, default .]
#
# The tree is only read as data, nothing in it is executed. The Dockerfile's @sha256 digest is dropped and the tag's
# variant (e.g. -alpine) is kept, because compose-drift.yml compares `repo:tag`. An unreadable tag, FROM lines of one
# image that disagree, or an image missing from the compose file fails the script and leaves the compose file unchanged.
set -euo pipefail

ROOT="${1:-.}"
COMPOSE=docker/shared/compose.yml
fail() { echo "::error file=$1::$2" >&2; exit 1; }

[[ -f "$ROOT/$COMPOSE" ]] || fail "$COMPOSE" "$COMPOSE not found."
WORK=$(mktemp -d)
trap 'rm -rf "${WORK:?}"' EXIT
cat "$ROOT/$COMPOSE" > "$WORK/compose.yml"

# sync <image repo> <Dockerfile>
sync() {
  local repo="$1" dockerfile="$2" repo_re="${1//./\\.}" lines line tag="" found
  local from_re="^FROM ${repo_re}:([A-Za-z0-9_][A-Za-z0-9._-]{0,127})(@sha256:[0-9a-f]{64})?( +[Aa][Ss] +[A-Za-z0-9._-]+)?\$"
  [[ -f "$ROOT/$dockerfile" ]] || fail "$dockerfile" "$dockerfile not found."
  # Every FROM line that names the image, in any form, so one that from_re can't read is an error, not a skip.
  lines=$(grep -E "^[[:space:]]*FROM[[:space:]].*${repo_re}([:@[:space:]]|\$)" "$ROOT/$dockerfile" || true)
  [[ -n "$lines" ]] || fail "$dockerfile" "No 'FROM ${repo}:<tag>' line found in $dockerfile."
  while IFS= read -r line; do
    [[ "$line" =~ $from_re ]] || fail "$dockerfile" "Cannot read the ${repo} tag from a FROM line in $dockerfile."
    [[ -z "$tag" || "$tag" == "${BASH_REMATCH[1]}" ]] \
      || fail "$dockerfile" "$dockerfile has FROM lines with different ${repo} tags: $tag and ${BASH_REMATCH[1]}."
    tag="${BASH_REMATCH[1]}"
  done <<< "$lines"

  found=$(grep -cE "^[[:space:]]+image:[[:space:]]+${repo_re}:" "$WORK/compose.yml" || true)
  (( found > 0 )) || fail "$COMPOSE" "No service in $COMPOSE uses ${repo}."
  sed -E "s|^([[:space:]]+image:[[:space:]]+)${repo_re}:[^[:space:]]+|\1${repo}:${tag}|" "$WORK/compose.yml" > "$WORK/next.yml"
  cat "$WORK/next.yml" > "$WORK/compose.yml"
  echo "${repo}: ${tag}"
}

sync flyway/flyway system/db/Dockerfile
# A system without sign-in has no Keycloak Dockerfile, so there is no tag to follow.
if [[ -f "$ROOT/docker/keycloak/Dockerfile" ]]; then sync quay.io/keycloak/keycloak docker/keycloak/Dockerfile
else echo "quay.io/keycloak/keycloak: skipped, no docker/keycloak/Dockerfile"; fi
sync wiremock/wiremock external-systems/stubs/Dockerfile

if cmp -s "$WORK/compose.yml" "$ROOT/$COMPOSE"; then echo "$COMPOSE already matches."
else cat "$WORK/compose.yml" > "$ROOT/$COMPOSE"; echo "$COMPOSE updated."; fi

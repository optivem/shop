#!/usr/bin/env bash
# Sourced by setup-gcp.sh: checks that the runtime secrets in Secret Manager hold a value.
#
# secret_has_version <secret>   0 when the secret has an enabled version
# require_secret_versions <secret>...   prints an error naming each secret without a version and returns 1;
#   the setup runs it last, so a secret that was created empty and never filled (the value is written out of band,
#   e.g. terraform/neon.sh) fails the setup instead of failing every acceptance stage later at deploy-keycloak.
# Needs PROJECT_ID.
secret_has_version() {
  # stderr dropped: gcloud warns "filter keys were not present" whenever a secret has no versions yet
  [[ -n "$(gcloud secrets versions list "$1" --project="$PROJECT_ID" --filter=state:ENABLED --limit=1 --format='value(name)' 2> /dev/null)" ]]
}

require_secret_versions() {
  local s missing=0
  for s in "$@"; do
    if secret_has_version "$s"; then
      echo "  ✅ Secret $s has a value"
    else
      echo "  ❌ Secret $s has no version (no value stored) in project $PROJECT_ID" >&2
      missing=1
    fi
  done
  return "$missing"
}

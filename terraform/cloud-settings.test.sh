#!/usr/bin/env bash
# Tests where terraform/cloud-settings.sh finds the repo: CLOUD_REPO_ROOT when set (the scripts run from a copy in
# another folder), else the folder above it. Run: bash terraform/cloud-settings.test.sh   (exit 0 = all passed)
# The cloud.yaml reads need yq; without it those cases are skipped.
set -euo pipefail
cd "$(dirname "$0")"
SETTINGS="$PWD/cloud-settings.sh"
FAILED=0
check() {  # check <name> <expected> <actual>
  if [[ "$3" == "$2" ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected [$2], got [$3]"; FAILED=1; fi
}

echo "cloud-settings repo root (terraform/cloud-settings.sh)"

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
# A copy of the scripts in one folder, with its own cloud.yaml and no Keycloak image ...
mkdir -p "$TMP/copy/terraform"
cp "$SETTINGS" "$TMP/copy/terraform/cloud-settings.sh"
printf 'system: copysys\n' > "$TMP/copy/cloud.yaml"
# ... and the repo in another, with its cloud.yaml and the Keycloak image
mkdir -p "$TMP/repo/docker/keycloak"
printf 'system: reposys\n' > "$TMP/repo/cloud.yaml"
touch "$TMP/repo/docker/keycloak/Dockerfile"
COPY=$(cd "$TMP/copy" && pwd)
REPO=$(cd "$TMP/repo" && pwd)

# Runs <code> in a child shell that sources the copy's cloud-settings.sh, with the given environment
run() {  # run <CLOUD_REPO_ROOT or empty> <code>
  local vars=()
  [[ -z "$1" ]] || vars=("CLOUD_REPO_ROOT=$1")
  env -u CLOUD_SETTINGS_FILE -u CLOUD_REPO_ROOT ${vars[@]+"${vars[@]}"} bash -c "source '$COPY/terraform/cloud-settings.sh'; $2"
}

# 1. CLOUD_REPO_ROOT set: the repo's cloud.yaml and Keycloak image, not the copy's
check "with CLOUD_REPO_ROOT, reads the repo's cloud.yaml" "$REPO/cloud.yaml" "$(run "$REPO" 'printf %s "$CLOUD_SETTINGS_FILE"')"
check "with CLOUD_REPO_ROOT, sees the repo's Keycloak image" "true" "$(run "$REPO" cs_dockerfile_has_keycloak)"

# 2. Unset: the folder above the script, as before
check "without it, reads the cloud.yaml next to the scripts" "$COPY/cloud.yaml" "$(run "" 'printf %s "$CLOUD_SETTINGS_FILE"')"
check "without it, sees no Keycloak image next to the scripts" "false" "$(run "" cs_dockerfile_has_keycloak)"

# 3. CLOUD_SETTINGS_FILE (the pipelines' actions) still wins
check "CLOUD_SETTINGS_FILE wins over CLOUD_REPO_ROOT" "/elsewhere/cloud.yaml" \
  "$(CLOUD_SETTINGS_FILE=/elsewhere/cloud.yaml CLOUD_REPO_ROOT="$REPO" bash -c "source '$COPY/terraform/cloud-settings.sh'; printf %s \"\$CLOUD_SETTINGS_FILE\"")"

# 4. The values read
if command -v yq > /dev/null 2>&1; then
  check "with CLOUD_REPO_ROOT, system comes from the repo" "reposys" "$(run "$REPO" "cs_read '.system'")"
  check "without it, system comes from the copy" "copysys" "$(run "" "cs_read '.system'")"
else
  echo "  - yq not installed: skipped the cloud.yaml reads"
fi

exit "$FAILED"

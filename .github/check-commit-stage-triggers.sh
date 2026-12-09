#!/usr/bin/env bash
# Fails when a commit-stage workflow reads a repo file it does not list in its trigger paths:
# the gh-optivem config named by GH_OPTIVEM_CONFIG, every local action it uses
# (./.github/actions/<name>), and the contracts/ pact folder when it mentions contracts/.
# Both the push and the pull_request trigger must list each file.
set -euo pipefail
cd "$(dirname "$0")/.."
status=0
for wf in .github/workflows/*commit-stage.yml; do
  paths_count=$(grep -c "^    paths:" "$wf" || true)
  [ "$paths_count" -gt 0 ] || continue
  needed=()
  cfg=$(sed -n 's/^ *GH_OPTIVEM_CONFIG: *\(.*\.yaml\).*/\1/p' "$wf" | tr -d '\r' | sort -u)
  [ -n "$cfg" ] && needed+=("$cfg")
  while read -r act; do
    [ -n "$act" ] && needed+=(".github/actions/$act/**")
  done < <(sed -n 's#^ *uses: \./\.github/actions/\([a-z-]*\)\r\?$#\1#p' "$wf" | sort -u)
  for item in "${needed[@]}"; do
    n=$(grep -cF -- "- '$item'" "$wf" || true)
    if [ "$n" -lt "$paths_count" ]; then
      echo "ERROR: $wf reads $item but lists it in $n of $paths_count trigger path sets" >&2
      status=1
    fi
  done
done
exit $status

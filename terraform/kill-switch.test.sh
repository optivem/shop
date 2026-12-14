#!/usr/bin/env bash
# Tests the retry condition of terraform/kill-switch.sh. Run: bash terraform/kill-switch.test.sh   (exit 0 = all passed)
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=terraform/kill-switch.sh
source ./kill-switch.sh

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0
check() {  # check <name> <expected: retry|no-retry> <file>
  local got=no-retry
  _is_propagation_403 "$3" && got=retry
  if [[ "$2" == "$got" ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected $2, got $got"; FAILED=1; fi
}

echo "_is_propagation_403 (terraform/kill-switch.sh)"

cat > "$WORK/propagation" <<'T'
google_cloudfunctions2_function.billing_kill_switch: Creating...
╷
│ Error: Error creating function: googleapi: Error 403: Caller does not have required permission to use project shop-1. Propagation of the new permission may take a few minutes.
│
│   with google_cloudfunctions2_function.billing_kill_switch,
│   on billing-kill-switch.tf line 139, in resource "google_cloudfunctions2_function" "billing_kill_switch":
╵
T
check "propagation 403 on the function is retried" retry "$WORK/propagation"

cat > "$WORK/other403" <<'T'
google_cloudfunctions2_function.billing_kill_switch: Creating...
╷
│ Error: Error creating bucket: googleapi: Error 403: The billing account for the owning project is disabled
│
│   with google_storage_bucket.functions_source,
╵
T
check "unrelated 403 during the kill-switch create is not retried" no-retry "$WORK/other403"

cat > "$WORK/other" <<'T'
google_cloudfunctions2_function.billing_kill_switch: Creating...
╷
│ Error: Error creating function: googleapi: Error 400: Invalid runtime
│
│   with google_cloudfunctions2_function.billing_kill_switch,
╵
T
check "another error on the function is not retried" no-retry "$WORK/other"

echo "apply_retrying_propagation_403: re-plan check"
# terraform is stubbed: the first apply fails with the propagation 403, the re-plan holds an update (or only creates)
terraform() {
  case "$1" in
    show) if [[ "$(basename "$2")" == "first" ]]; then echo '{"resource_changes":[{"address":"google_project.this","change":{"actions":["create"],"after":{"project_id":"shop-1"}}}]}'; else cat "$WORK/replan.json"; fi ;;
    apply) echo x >> "$WORK/applies"; if (( $(wc -l < "$WORK/applies") == 1 )); then cat "$WORK/propagation"; return 1; fi; echo applied ;;
    plan) ;;
  esac
}
sleep() { :; }
run_case() {  # run_case <name> <expected: applied|refused> <replan json>
  echo "$3" > "$WORK/replan.json"; : > "$WORK/applies"
  local out rc=0
  out=$(apply_retrying_propagation_403 "$WORK/first" 2>&1) || rc=$?
  local got=refused; (( $(wc -l < "$WORK/applies") == 2 && rc == 0 )) && got=applied
  if [[ "$2" == "$got" ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected $2, got $got (rc=$rc)"; FAILED=1; fi
  [[ "$2" == refused && "$out" != *"google_secret_manager_secret.x"* ]] && { echo "  ❌ $1: the change is not listed"; FAILED=1; }
  return 0
}
run_case "a create-only re-plan is applied" applied '{"resource_changes":[{"address":"a.b","change":{"actions":["create"]}}]}'
run_case "a re-plan with an update is not applied" refused '{"resource_changes":[{"address":"google_secret_manager_secret.x","change":{"actions":["update"]}}]}'
run_case "a re-plan with a delete is not applied" refused '{"resource_changes":[{"address":"google_secret_manager_secret.x","change":{"actions":["delete","create"]}}]}'

exit "$FAILED"

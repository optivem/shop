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

exit "$FAILED"

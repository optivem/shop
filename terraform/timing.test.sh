#!/usr/bin/env bash
# Tests terraform/timing.sh. Run: bash terraform/timing.test.sh   (exit 0 = all passed)
# Each case runs a small script that sources the helper in a child shell, so its EXIT trap really fires.
set -euo pipefail
cd "$(dirname "$0")"
TIMING="$PWD/timing.sh"
FAILED=0
check() {  # check <name> <expected substring> <actual>
  if [[ "$3" == *"$2"* ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected [$2] in [$3]"; FAILED=1; fi
}
check_not() {  # check_not <name> <unexpected substring> <actual>
  if [[ "$3" != *"$2"* ]]; then echo "  ✅ $1"; else echo "  ❌ $1: unexpected [$2] in [$3]"; FAILED=1; fi
}

echo "timing (terraform/timing.sh)"

# 1. Duration format
source "$TIMING"
trap - EXIT
check "75 s is 1m 15s" "1m 15s" "$(timing_format 75)"
check "8 s is 0m 8s" "0m 8s" "$(timing_format 8)"
check "an hour is 60m 0s" "60m 0s" "$(timing_format 3600)"

# 2. A run that succeeds: start, end, total and each step, with the given durations
OUT=$(bash -c "source '$TIMING'; step_start 'Plan'; SECONDS=\$((SECONDS + 65)); step_start 'Apply'; SECONDS=\$((SECONDS + 8)); step_end")
check "prints a step line when it starts" "Plan" "$OUT"
check "summary has the start time" "Started:  " "$OUT"
check "summary has the end time" "Finished: " "$OUT"
check "summary has the total" "Total:    1m 13s" "$OUT"
check "summary has the first step's duration" "1m 5s  Plan" "$OUT"
check "summary has the second step's duration" "0m 8s  Apply" "$OUT"
check_not "a success names no failed step" "Failed" "$OUT"

# 3. A run that fails: the steps that ran are listed and the failing step is named; the exit status is kept
RC=0
OUT=$(bash -c "source '$TIMING'; step_start 'Plan'; step_start 'Apply'; SECONDS=\$((SECONDS + 3)); exit 7") || RC=$?
check "a failed run keeps its exit status" "7" "$RC"
check "a failed run still lists the finished step" "  Plan" "$OUT"
check "a failed run lists the running step" "0m 3s  Apply  ❌ failed here" "$OUT"
check "a failed run names the failing step" "Failed (exit 7) in step: Apply" "$OUT"

# 4. A failure outside a step
RC=0
OUT=$(bash -c "source '$TIMING'; step_start 'Plan'; step_end; exit 2") || RC=$?
check "a failure between steps says so" "Failed (exit 2) outside a timed step" "$OUT"

if (( FAILED )); then echo "❌ timing: some tests failed"; exit 1; fi
echo "✅ timing: all tests passed"

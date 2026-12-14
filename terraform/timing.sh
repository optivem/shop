#!/usr/bin/env bash
# Sourced by setup-gcp.sh, teardown-gcp.sh and teardown-everything.sh: times the run and each of its steps.
#
# step_start <name>   Ends the step running (if any) and starts <name>; prints "⏱  HH:MM:SS  <name>".
# step_end            Ends the step running; the next step_start does it too, and so does the exit.
#
# Sourcing it records the start time and installs an EXIT trap that prints the summary: start time, end time, total
# duration and the duration of each step (local wall-clock HH:MM:SS, durations as "Xm Ys"). The trap also runs when the
# script fails: the steps that ran are listed and the step that was running is named as the one that failed.
# The script must not set its own EXIT trap afterwards (it would replace this one).

TIMING_START_SECONDS=$SECONDS
TIMING_START_CLOCK=$(date +%H:%M:%S)
TIMING_NAMES=()
TIMING_DURATIONS=()
TIMING_CURRENT=""
TIMING_CURRENT_START=0

# timing_format <seconds>: 75 -> "1m 15s", 8 -> "0m 8s"
timing_format() { printf '%dm %ds' $(( $1 / 60 )) $(( $1 % 60 )); }

step_end() {
  [[ -n "$TIMING_CURRENT" ]] || return 0
  TIMING_NAMES+=("$TIMING_CURRENT")
  TIMING_DURATIONS+=("$(( SECONDS - TIMING_CURRENT_START ))")
  TIMING_CURRENT=""
}

step_start() {
  step_end
  TIMING_CURRENT="$1"
  TIMING_CURRENT_START=$SECONDS
  echo "⏱  $(date +%H:%M:%S)  $1"
}

# The EXIT trap: $? is the script's exit status
timing_summary() {
  local rc=$? i failed=""
  [[ $rc -eq 0 ]] || failed="$TIMING_CURRENT"
  step_end
  echo ""
  echo "⏱  Timings"
  echo "  Started:  $TIMING_START_CLOCK"
  echo "  Finished: $(date +%H:%M:%S)"
  echo "  Total:    $(timing_format $(( SECONDS - TIMING_START_SECONDS )))"
  for i in "${!TIMING_NAMES[@]}"; do
    echo "  $(timing_format "${TIMING_DURATIONS[$i]}")  ${TIMING_NAMES[$i]}${failed:+$([[ "${TIMING_NAMES[$i]}" == "$failed" ]] && echo '  ❌ failed here')}"
  done
  if [[ $rc -ne 0 ]]; then
    if [[ -n "$failed" ]]; then echo "  ❌ Failed (exit $rc) in step: $failed"; else echo "  ❌ Failed (exit $rc) outside a timed step"; fi
  fi
  return 0
}
trap timing_summary EXIT

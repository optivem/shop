#!/usr/bin/env bash
# Tests ask (terraform/prompt.sh). Run: bash terraform/prompt.test.sh   (exit 0 = all passed)
# A named pipe stands in for the terminal (ASK_TTY), so the timing of a real session can be replayed:
# a stray newline waiting before the prompt, then an empty Enter, then the answer.
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=terraform/prompt.sh
source ./prompt.sh

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0
check() {  # check <name> <expected> <actual>
  if [[ "$2" == "$3" ]]; then echo "  ✅ $1"; else echo "  ❌ $1: expected [$2], got [$3]"; FAILED=1; fi
}

# Replays the terminal: writes each step's text into the pipe, after its delay (seconds)
terminal() {  # terminal <pipe> <delay> <text> [<delay> <text>]...
  local pipe="$1"; shift
  (
    exec > "$pipe"
    while (( $# )); do sleep "$1"; printf '%b' "$2"; shift 2; done
  ) &
}

echo "ask (terraform/prompt.sh)"

# 1. A stray newline already waiting is dropped, an empty Enter asks again, the typed answer is taken
mkfifo "$WORK/tty1"
terminal "$WORK/tty1" 0 '\n' 0.5 '\n' 0.3 'shop\n'
# (read -p shows its prompt only on a real terminal, so a pipe can't count the prompts; the answer proves the re-ask)
ANSWER=""; ASK_TTY="$WORK/tty1" ask "confirm: " ANSWER 2> /dev/null
check "stray newline dropped, empty Enter asks again" "shop" "$ANSWER"
wait

# 2. A Windows line ending is not part of the answer
mkfifo "$WORK/tty2"
terminal "$WORK/tty2" 0.3 'shop\r\n'
ANSWER=""; ASK_TTY="$WORK/tty2" ask "confirm: " ANSWER 2> /dev/null
check "carriage return stripped" "shop" "$ANSWER"
wait

# 3. Ctrl-D (end of input) cancels: non-zero, no answer
mkfifo "$WORK/tty3"
terminal "$WORK/tty3" 0.3 ''
ANSWER=""; rc=0; ASK_TTY="$WORK/tty3" ask "confirm: " ANSWER > /dev/null 2>&1 || rc=$?
check "Ctrl-D returns 1" 1 "$rc"
check "Ctrl-D leaves no answer" "" "$ANSWER"
wait

# 4. No terminal (CI, input piped in): one line from stdin
ANSWER=""; ASK_TTY="$WORK/missing" ask "confirm: " ANSWER 2> /dev/null <<< "shop"
check "no terminal: reads stdin" "shop" "$ANSWER"

if (( FAILED )); then echo "❌ ask: some tests failed"; exit 1; fi
echo "✅ ask: all tests passed"

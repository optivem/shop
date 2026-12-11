#!/usr/bin/env bash
# Sourced by setup-gcp.sh, teardown-gcp.sh and teardown-everything.sh: asks the person at the terminal.
#
# ask <prompt> <variable>
#   Reads the answer from the terminal (/dev/tty), not stdin: on Windows (Git Bash), a CLI the script ran before
#   (gh, neonctl, gcloud) can leave a stray newline in the input, which a plain read takes as an empty answer and the
#   script then aborted without waiting. So: input already waiting is dropped first, and an empty answer asks again.
#   Returns 1 on Ctrl-D (no answer). With no terminal (CI, input piped in), reads one line from stdin instead.
#   ASK_TTY replaces /dev/tty (terraform/prompt.test.sh points it at a pipe).
ask() {
  local prompt="$1" tty="${ASK_TTY:-/dev/tty}" __ask_answer="" __ask_drop __ask_fd
  # Opening the terminal is the check that there is one; one open serves the drop and the answer
  if exec {__ask_fd}< "$tty" 2> /dev/null; then
    while read -r -t 0.1 __ask_drop <&"$__ask_fd"; do :; done   # drop input typed ahead or left behind
    while [[ -z "$__ask_answer" ]]; do
      read -r -p "$prompt" __ask_answer <&"$__ask_fd" || { exec {__ask_fd}<&-; echo ""; return 1; }
      __ask_answer="${__ask_answer%$'\r'}"
    done
    exec {__ask_fd}<&-
  else
    read -r -p "$prompt" __ask_answer || return 1
    __ask_answer="${__ask_answer%$'\r'}"
  fi
  printf -v "$2" '%s' "$__ask_answer"
}

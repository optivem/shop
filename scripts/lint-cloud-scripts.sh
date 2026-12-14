#!/usr/bin/env bash
# Lints the cloud scripts for the three pitfalls that broke them on Windows (Git Bash). Prints file:line: message for each
# one and exits 1; exits 0 when there is none.
#   1. a `read -p` (any read option cluster with p) anywhere but terraform/prompt.sh: on Windows a stray newline left by
#      a CLI is taken as the answer; use `ask` from terraform/prompt.sh
#   2. a `psql` call with an option after the connection string: psql on Windows stops reading options at the first
#      other argument, ignores the rest and waits at its prompt; put the connection string last
#   3. a CLI call (gh, gcloud, psql, ...) inside a loop that reads its list from stdin, when the call is not detached
#      (`< /dev/null`) and not fed otherwise: the CLI eats the rest of the loop's input; read the list on another fd
#      (`read ... <&3`, `done 3< ...`)
# Usage: bash scripts/lint-cloud-scripts.sh [file...]   (default: setup-gcp.sh, teardown-*.sh, terraform/**/*.sh)
set -euo pipefail
cd "$(dirname "$0")/.."

if (( $# > 0 )); then
  files=("$@")
else
  files=()
  while IFS= read -r f; do files+=("$f"); done < <(
    { ls setup-gcp.sh teardown-*.sh 2> /dev/null; find terraform -name '*.sh' ! -name '*.test.sh' 2> /dev/null; } | sort -u
  )
fi

status=0
for f in "${files[@]}"; do
  tr -d '\r' < "$f" | awk -v file="$f" '
    # Splits s into TOK[1..NT] (ISSEP[i] = 1 for the separators ; | & ( )); returns the open quote at the end, if any
    function tokenize(s,    i, c, q, cur, has, n, prev) {
      NT = 0; q = ""; cur = ""; has = 0; n = length(s); prev = ""
      for (i = 1; i <= n; i++) {
        c = substr(s, i, 1)
        if (q == "\047") { cur = cur c; if (c == "\047") q = ""; continue }
        if (q == "\"") {
          if (c == "\\") { cur = cur c substr(s, i + 1, 1); i++; continue }
          cur = cur c; if (c == "\"") q = ""; continue
        }
        if (c == "\\") { cur = cur c substr(s, i + 1, 1); i++; has = 1; prev = c; continue }
        if (c == "\047" || c == "\"") { q = c; cur = cur c; has = 1; prev = c; continue }
        if (c == "#" && !has) break
        if (c == " " || c == "\t") { if (has) { NT++; TOK[NT] = cur; ISSEP[NT] = 0; cur = ""; has = 0 } prev = c; continue }
        if (c == "&" && (prev == ">" || prev == "<")) { cur = cur c; has = 1; prev = c; continue }
        if (c == ";" || c == "|" || c == "&" || c == "(" || c == ")") {
          if (has) { NT++; TOK[NT] = cur; ISSEP[NT] = 0; cur = ""; has = 0 }
          NT++; TOK[NT] = c; ISSEP[NT] = 1; prev = c; continue
        }
        cur = cur c; has = 1; prev = c
      }
      if (has) { NT++; TOK[NT] = cur; ISSEP[NT] = 0 }
      return q
    }
    function report(ln, msg) { print file ":" ln ": " msg; bad = 1 }
    function anyfed(   k) { for (k = 1; k <= depth; k++) if (FED[k]) return 1; return 0 }
    function takes_value(t) {
      if (t ~ /^--(command|file|set|variable|dbname|host|port|username|output|field-separator|record-separator|pset|table-attr|log-file)$/) return 1
      if (t ~ /^-[A-Za-z]+$/ && substr(t, length(t)) ~ /[cfvdhpUoFPRTL]/) return 1
      return 0
    }
    function analyze(ln, from, to, piped,    j, w, kw, cmd, redirect, positional, t, k, opt) {
      # first word: skip keywords, assignments and wrappers
      w = 0
      for (j = from; j <= to; j++) {
        t = TOK[j]
        if (t == "do") { depth++; FED[depth] = pend_fed; pending = 0; continue }
        if (t == "while" || t == "until") { pending = 1; pend_fed = 0; continue }
        if (t == "for" || t == "select") { pending = 1; pend_fed = 0; continue }
        if (t ~ /^(then|else|elif|if|!|\{|exec|command|time)$/ || t ~ /^[A-Za-z_][A-Za-z0-9_]*=/) continue
        w = j; break
      }
      if (!w) return
      cmd = TOK[w]
      redirect = 0
      for (k = w; k <= to; k++) if (TOK[k] ~ /^[0-9]*<[^(]?/ || TOK[k] == "<") redirect = 1
      if (cmd == "done") { if (depth > 0) depth--; return }
      if (cmd == "read") {
        if (pending && !redirect) pend_fed = 1
        for (k = w + 1; k <= to; k++) {
          t = TOK[k]
          if (t !~ /^-[A-Za-z]+$/) break
          if (t ~ /p/) { if (file !~ /(^|\/)prompt\.sh$/) report(ln, "read -p outside terraform/prompt.sh: use ask (a stray newline answers it on Windows)"); break }
          if (substr(t, length(t)) ~ /[adinNtu]/) k++
        }
        return
      }
      if (cmd == "psql") {
        positional = 0
        for (k = w + 1; k <= to; k++) {
          t = TOK[k]
          if (t ~ /^[0-9]*[<>]/) break
          if (t ~ /^-./) {
            if (positional) { report(ln, "psql option " t " after the connection string: Windows psql ignores it and hangs; put the connection string last"); break }
            if (takes_value(t)) k++
          } else positional = 1
        }
      }
      if (anyfed() && !piped && !redirect && cmd ~ /^(gh|gcloud|neonctl|npx|terraform|psql|neon_psql|yq|node|curl|az|docker|kubectl|helm)$/)
        report(ln, cmd " in a loop that reads stdin, not detached: add </dev/null or read the list on another fd")
    }
    { L[NR] = $0 }
    END {
      n = NR; i = 1
      while (i <= n) {
        ln = i; line = L[i]; i++
        while (1) {
          if (line ~ /\\[ \t]*$/ && line !~ /^[ \t]*#/) { sub(/\\[ \t]*$/, "", line); if (i > n) break; line = line " " L[i]; i++; continue }
          if (tokenize(line) != "" && i <= n) { line = line "\n" L[i]; i++; continue }
          break
        }
        tokenize(line)
        # heredoc bodies are data: skip to the terminator
        for (k = 1; k <= NT; k++) {
          t = TOK[k]
          if (t ~ /^<<-?$/ && k < NT) hd = TOK[k + 1]
          else if (t ~ /^<<-?[^<]/) { hd = t; sub(/^<<-?/, "", hd) }
          else continue
          gsub(/[\047"\\]/, "", hd)
          while (i <= n && L[i] !~ ("^[ \t]*" hd "[ \t]*$")) i++
          i++
          break
        }
        start = 1; piped = 0
        for (k = 1; k <= NT + 1; k++) {
          if (k > NT || ISSEP[k]) {
            if (k - 1 >= start) analyze(ln, start, k - 1, piped)
            piped = (k <= NT && TOK[k] == "|" && !(k > 1 && TOK[k - 1] == "|") && !(k < NT && TOK[k + 1] == "|"))
            start = k + 1
          }
        }
      }
      exit bad
    }
  ' || status=1
done
exit "$status"

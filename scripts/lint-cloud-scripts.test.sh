#!/usr/bin/env bash
# Tests scripts/lint-cloud-scripts.sh with known-bad and known-good samples. Run: bash scripts/lint-cloud-scripts.test.sh   (exit 0 = all passed)
set -euo pipefail
cd "$(dirname "$0")/.."
LINT="$PWD/scripts/lint-cloud-scripts.sh"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
FAILED=0

# lint_case <name> <expected: pass | <line number the lint must name>> <script text>
lint_case() {
  local name="$1" expect="$2" f="$WORK/sample.sh" out rc=0
  printf '%s\n' "$3" > "$f"
  out=$(bash "$LINT" "$f" 2>&1) || rc=$?
  if [[ "$expect" == pass ]]; then
    if (( rc == 0 )); then echo "  ✅ $name"; else echo "  ❌ $name: expected pass, got [$out]"; FAILED=1; fi
  elif (( rc == 1 )) && [[ "$out" == *"sample.sh:$expect: "* ]]; then echo "  ✅ $name"
  else echo "  ❌ $name: expected a finding at line $expect, got rc=$rc [$out]"; FAILED=1; fi
}

echo "lint-cloud-scripts"

lint_case "read -p is flagged" 2 'echo hi
read -r -p "ok? " ANSWER'
lint_case "read -rp is flagged" 1 'read -rp "ok? " ANSWER'
lint_case "read -r -a is fine" pass 'read -r -a LIST <<< "a b"'
lint_case "read -p in a comment is fine" pass '# read -p "ok? " x'

lint_case "psql option after the connection string is flagged" 3 'x=1
y=2
psql "$CONN" -c "SELECT 1"'
lint_case "psql option after the connection string, on a continued line" 1 'psql -X \
  "$CONN" \
  --single-transaction'
lint_case "psql options before the connection string are fine" pass 'psql -X -q -v ON_ERROR_STOP=1 -c "SELECT 1" "$CONN"
psql -Atqc "SELECT 1" "$CONN"'
lint_case "psql with -f - and a heredoc is fine" pass 'psql -X -f - "$CONN" <<SQL
SELECT 1; psql "$CONN" -c x
SQL'

lint_case "CLI in a stdin-fed loop is flagged" 3 'while IFS= read -r env; do
  echo "$env"
  gh variable set X --env "$env" --body 1
done <<< "$LIST"'
lint_case "CLI in a pipe-fed loop is flagged" 2 'echo "$LIST" | while read -r env; do
  gcloud run services delete "$env"
done'
lint_case "detached CLI in a stdin-fed loop is fine" pass 'while IFS= read -r env; do
  gh variable set X --env "$env" --body 1 < /dev/null
done <<< "$LIST"'
lint_case "loop reading on another fd is fine" pass 'while IFS= read -r env <&3; do
  if ! out=$(gh api "repos/x/$env" 2>&1 > /dev/null); then echo "$out"; fi
  gh variable set X --env "$env" --body 1
done 3<<< "$LIST"'
lint_case "CLI outside a loop is fine" pass 'gh variable set X --body 1
for env in a b; do gh variable set X --env "$env"; done'
lint_case "CLI after a stdin-fed loop is fine" pass 'while read -r e; do echo "$e"; done <<< "$LIST"
gh variable set X --body 1'

echo "the repo's cloud scripts"
if bash "$LINT"; then echo "  ✅ pass on the current scripts"; else echo "  ❌ the lint fails on the current scripts"; FAILED=1; fi

if (( FAILED )); then echo "❌ lint-cloud-scripts: some tests failed"; exit 1; fi
echo "✅ lint-cloud-scripts: all tests passed"

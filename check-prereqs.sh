#!/usr/bin/env bash
# Check every local tool this repo uses and print an install hint for each missing one.
# Required (build and tests) missing -> exit 1. Optional (cloud work) missing -> warning only.
# Usage: ./check-prereqs.sh           all tools
#        ./check-prereqs.sh --cloud   only the cloud tools, all required (used by setup-gcp.sh)

# Print the install command for the detected OS (reproducible route: reopen the repo in the devcontainer)
install_hint() {
  local winget_id="$1" brew_pkg="$2" other_note="$3"
  if [[ -z "$winget_id" ]]; then
    echo "   Install: $other_note"
  else
    case "$(uname -s)" in
      MINGW*|MSYS*|CYGWIN*) echo "   Install: winget install --id $winget_id -e   (then restart the terminal; in VS Code, restart VS Code)" ;;
      Darwin*)              echo "   Install: brew install $brew_pkg" ;;
      *)                    echo "   Install: $other_note" ;;
    esac
  fi
  echo "   Or reopen the repo in the devcontainer, which has every tool pinned."
}

set -uo pipefail
CLOUD=false
[[ "${1:-}" == --cloud ]] && CLOUD=true
MISSING_REQUIRED=0
MISSING_OPTIONAL=0

# check <required|optional> <label> <version-cmd> <version-regex> <ready-test> <ready-state> <winget-id> <brew-pkg> <other-note> [<ready-fix>]
# Three outcomes: not installed / wrong version (install hint), installed but not <ready-state> (ready-fix only), or OK.
check() {
  local kind="$1" label="$2" vcmd="$3" want="$4" ready="$5" state="$6" fix="${10:-}"
  local out versions version problem="" reinstall=1
  if ! out=$(eval "$vcmd" 2>&1); then
    problem="not installed"
  else
    versions=$(grep -oE '[0-9]+(\.[0-9]+)+' <<< "$out")
    if [[ -n "$want" ]]; then
      version=$(grep -E "$want" <<< "$versions" | tail -1)
      [[ -z "$version" ]] && problem="found ${versions%%$'\n'*}, wrong version"
    else
      version="${versions%%$'\n'*}"
    fi
    if [[ -z "$problem" && -n "$ready" ]] && ! eval "$ready" &> /dev/null; then
      problem="${version:+$version }installed, not $state"
      reinstall=0
    fi
  fi
  if [[ -z "$problem" ]]; then
    echo "  ✅ $label${version:+ ($version)}"
    return
  fi
  if [[ "$kind" == required ]]; then
    echo "  ❌ $label: $problem"
    MISSING_REQUIRED=$((MISSING_REQUIRED + 1))
  else
    echo "  ⚠️  $label: $problem (optional)"
    MISSING_OPTIONAL=$((MISSING_OPTIONAL + 1))
  fi
  (( reinstall )) && install_hint "$7" "$8" "$9"
  [[ -n "$fix" ]] && echo "   $( (( reinstall )) && echo Then || echo Fix): $fix"
}

check_gh() {
  check required "gh CLI" "gh --version" "" "gh auth status" authenticated GitHub.cli gh "https://cli.github.com" "gh auth login"
}

if [[ "$CLOUD" == true ]]; then
  echo "Required (cloud work: setup-gcp.sh):"
  check_gh
  cloud_kind=required
else
echo "Required (build and tests):"
check required ".NET SDK 11" "dotnet --list-sdks" '^11\.' "" "" Microsoft.DotNet.SDK.11 dotnet-sdk "https://dotnet.microsoft.com/download/dotnet/11.0"
check required "JDK 21" "java -version" '^21\.' "" "" Microsoft.OpenJDK.21 openjdk@21 "https://learn.microsoft.com/java/openjdk/download"
check required "Node.js 26" "node --version" '^26\.' "" "" OpenJS.NodeJS.LTS node@26 "https://nodejs.org/en/download"
check required "Docker" "docker --version" "" "docker info" running Docker.DockerDesktop --cask\ docker "https://docs.docker.com/engine/install/" "start Docker Desktop (or the Docker daemon)"
check_gh
check required "gh optivem extension" "gh extension list | grep optivem/gh-optivem" "" "" "" "" "" "gh extension install optivem/gh-optivem"

echo ""
echo "Optional (cloud work: setup-gcp.sh, docs/operations/*):"
cloud_kind=optional
fi
# gcloud runs on Python: when it is installed but cannot find one, fail here with fix steps instead of later in setup
gcloud_py_failed=0
if command -v gcloud >/dev/null 2>&1; then
  gcloud_py_ok=1
  gcloud_py_out=$(gcloud --version 2>&1) || gcloud_py_ok=0
  grep -qi 'python' <<< "$gcloud_py_out" && gcloud_py_ok=0
  if (( ! gcloud_py_ok )); then
    gcloud_py_failed=1
    if [[ "$cloud_kind" == required ]]; then
      echo "  ❌ gcloud CLI: installed, but it cannot find a working Python"
      MISSING_REQUIRED=$((MISSING_REQUIRED + 1))
    else
      echo "  ⚠️  gcloud CLI: installed, but it cannot find a working Python (optional)"
      MISSING_OPTIONAL=$((MISSING_OPTIONAL + 1))
    fi
    echo "   gcloud said: $(head -n 3 <<< "$gcloud_py_out" | tr '\r\n' '  ')"
    echo "   Fix, step by step:"
    echo "   1. Install Python 3 if you have none (Windows: winget install Python.Python.3.12; macOS: brew install python; Linux: your distro's python3 package)."
    echo "   2. Point gcloud at it permanently:"
    echo "      Windows: setx CLOUDSDK_PYTHON \"<path to python.exe>\"   (then open a new terminal)"
    echo "      macOS/Linux: add 'export CLOUDSDK_PYTHON=<path to python3>' to ~/.bashrc or ~/.zshrc"
    echo "   Or reinstall the Google Cloud SDK with its bundled Python (Windows: winget install Google.CloudSDK; https://cloud.google.com/sdk/docs/install)."
    echo "   Check: gcloud --version runs with no Python warning."
  fi
fi
(( gcloud_py_failed )) || check "$cloud_kind" "gcloud CLI" "gcloud --version" "" "gcloud auth list --filter=status:ACTIVE --format='value(account)' | grep -q ." authenticated Google.CloudSDK --cask\ google-cloud-sdk "https://cloud.google.com/sdk/docs/install" "gcloud auth login"
check "$cloud_kind" "terraform CLI" "terraform version" "" "" "" Hashicorp.Terraform hashicorp/tap/terraform "https://developer.hashicorp.com/terraform/install"
# database.provider of cloud.yaml (neon, or none: no databases): the Neon tools are needed only for neon. Unreadable
# (no cloud.yaml, no yq, an unset key): neon, the default. yq itself is checked below.
DB_PROVIDER=neon
CLOUD_YAML="${CLOUD_SETTINGS_FILE:-${CLOUD_REPO_ROOT:-$(dirname "$0")}/cloud.yaml}"   # CLOUD_REPO_ROOT: the repo, when run from a copy
if [[ -f "$CLOUD_YAML" ]] && command -v yq >/dev/null 2>&1; then
  db_provider_read=$(yq -r '.database.provider // ""' "$CLOUD_YAML" 2>/dev/null | tr -d '\r') || db_provider_read=""
  [[ -z "$db_provider_read" ]] || DB_PROVIDER="$db_provider_read"
fi
if [[ "$DB_PROVIDER" == none ]]; then
  echo "  ✅ Database: none (database.provider in cloud.yaml): no neonctl needed"
else
  # neonctl: a global install, or npx, which terraform/neon.sh uses to run the pinned NEONCTL_VERSION when it is missing
  NEONCTL_PIN=$(sed -n 's/^NEONCTL_VERSION=//p' "$(dirname "$0")/terraform/neon.sh" | tr -d '\r')
  [[ -n "$NEONCTL_PIN" ]] || { echo "❌ Could not read NEONCTL_VERSION from terraform/neon.sh"; exit 1; }
  check "$cloud_kind" "neonctl CLI (or npx)" "if command -v neonctl >/dev/null; then neonctl --version; else command -v npx >/dev/null && echo 'via npx: neonctl@$NEONCTL_PIN'; fi" "" "" "" "" "" "npm i -g neonctl@$NEONCTL_PIN (or install Node.js, whose npx runs the pinned version)" "neonctl auth"
  # psql: setup-gcp.sh --env gives an environment its own Neon role and databases through SQL, which neonctl can't run
  check "$cloud_kind" "psql (PostgreSQL client)" "psql --version" "" "" "" PostgreSQL.PostgreSQL.16 libpq "apt install postgresql-client (Debian/Ubuntu)"
  # winget's PostgreSQL package is the full installer: install only the command-line tools, and put them on PATH
  if ! command -v psql >/dev/null 2>&1; then
    case "$(uname -s)" in
      MINGW*|MSYS*|CYGWIN*)
        echo "   Client only: winget install --id PostgreSQL.PostgreSQL.16 -e --override \"--mode unattended --enable-components commandlinetools --disable-components server,pgAdmin,stackbuilder\""
        echo "   Then: echo 'export PATH=\"\$PATH:/c/Program Files/PostgreSQL/16/bin\"' >> ~/.bashrc   (the installer doesn't add it to PATH)" ;;
    esac
  fi
fi
check "$cloud_kind" "jq" "jq --version" "" "" "" jqlang.jq jq "https://jqlang.org/download"
# yq (mikefarah/yq v4) reads cloud.yaml, the cloud settings (terraform/README.md, "Cloud settings")
check "$cloud_kind" "yq (mikefarah v4)" "yq --version" '^4\.' "" "" MikeFarah.yq yq "https://github.com/mikefarah/yq#install (the Go binary v4, not the Python yq)"

echo ""
if (( MISSING_REQUIRED > 0 )); then
  echo "❌ $MISSING_REQUIRED required tool(s) missing or not ready."
  exit 1
fi
[[ "$CLOUD" == true ]] && { echo "✅ All cloud tools present."; exit 0; }
echo "✅ All required tools present.$( (( MISSING_OPTIONAL > 0 )) && echo " $MISSING_OPTIONAL optional tool(s) missing (needed only for cloud work).")"

#!/usr/bin/env bash
# Check every local tool this repo uses and print an install hint for each missing one.
# Required (build and tests) missing -> exit 1. Optional (cloud work) missing -> warning only.
# Usage: ./check-prereqs.sh        Sourced (e.g. by setup-gcp.sh): only defines install_hint.

# Print the install command for the detected OS (reproducible route: reopen the repo in the devcontainer)
install_hint() {
  local winget_id="$1" brew_pkg="$2" other_note="$3"
  if [[ -z "$winget_id" ]]; then
    echo "   Install: $other_note"
  else
    case "$(uname -s)" in
      MINGW*|MSYS*|CYGWIN*) echo "   Install: winget install --id $winget_id -e   (then restart the terminal)" ;;
      Darwin*)              echo "   Install: brew install $brew_pkg" ;;
      *)                    echo "   Install: $other_note" ;;
    esac
  fi
  echo "   Or reopen the repo in the devcontainer, which has every tool pinned."
}

[[ "${BASH_SOURCE[0]}" != "$0" ]] && return 0

set -uo pipefail
MISSING_REQUIRED=0
MISSING_OPTIONAL=0

# check <required|optional> <label> <present-test> <winget-id> <brew-pkg> <other-note> [<after-install note>]
check() {
  local kind="$1" label="$2" test="$3"
  if eval "$test" &> /dev/null; then
    echo "  ✅ $label"
    return
  fi
  if [[ "$kind" == required ]]; then
    echo "  ❌ $label"
    MISSING_REQUIRED=$((MISSING_REQUIRED + 1))
  else
    echo "  ⚠️  $label (optional)"
    MISSING_OPTIONAL=$((MISSING_OPTIONAL + 1))
  fi
  install_hint "$4" "$5" "$6"
  [[ -n "${7:-}" ]] && echo "   Then: $7"
}

echo "Required (build and tests):"
check required ".NET SDK 11" "dotnet --list-sdks | grep -q '^11\.'" Microsoft.DotNet.SDK.11 dotnet-sdk "https://dotnet.microsoft.com/download/dotnet/11.0"
check required "JDK 21" "java -version 2>&1 | grep -q 'version \"21'" Microsoft.OpenJDK.21 openjdk@21 "https://learn.microsoft.com/java/openjdk/download"
check required "Node.js 26" "node --version | grep -q '^v26\.'" OpenJS.NodeJS.LTS node@26 "https://nodejs.org/en/download"
check required "Docker (running)" "docker info" Docker.DockerDesktop --cask\ docker "https://docs.docker.com/engine/install/"
check required "gh CLI (authenticated)" "gh auth status" GitHub.cli gh "https://cli.github.com" "gh auth login"
check required "gh optivem extension" "gh optivem --help" GitHub.cli gh "https://cli.github.com" "gh extension install optivem/gh-optivem"

echo ""
echo "Optional (cloud work: setup-gcp.sh, docs/operations/*):"
check optional "gcloud CLI (authenticated)" "gcloud auth list --filter=status:ACTIVE --format='value(account)' | grep -q ." Google.CloudSDK --cask\ google-cloud-sdk "https://cloud.google.com/sdk/docs/install" "gcloud auth login"
check optional "terraform CLI" "terraform version" Hashicorp.Terraform hashicorp/tap/terraform "https://developer.hashicorp.com/terraform/install"
check optional "neonctl CLI" "neonctl --version" "" "" "npm i -g neonctl" "neonctl auth"
check optional "jq" "jq --version" jqlang.jq jq "https://jqlang.org/download"

echo ""
if (( MISSING_REQUIRED > 0 )); then
  echo "❌ $MISSING_REQUIRED required tool(s) missing or not ready."
  exit 1
fi
echo "✅ All required tools present.$( (( MISSING_OPTIONAL > 0 )) && echo " $MISSING_OPTIONAL optional tool(s) missing (needed only for cloud work).")"

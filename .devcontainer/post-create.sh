#!/usr/bin/env bash
set -euo pipefail

# Named volumes are created root-owned; the login state in them must be writable by vscode
sudo chown -R "$(id -u):$(id -g)" "$HOME/.config/gcloud" "$HOME/.config/gh"
# ~/.claude/commands is a read-only bind mount from the host; skip it
sudo find "$HOME/.claude" -path "$HOME/.claude/commands" -prune -o -exec chown "$(id -u):$(id -g)" {} +
# npm's global prefix is nvm's, which vscode can write to, so these need no sudo.
# Claude Code is installed here rather than by a devcontainer feature, because features install as root
# and Claude Code's auto-updater then fails with no_permissions. Owned by vscode, it updates itself.
npm install -g --no-audit --no-fund @anthropic-ai/claude-code
# terraform/neon.sh holds the one pin for neonctl (NEONCTL_VERSION)
# shellcheck source=terraform/neon.sh
source terraform/neon.sh
npm install -g --no-audit --no-fund "neonctl@${NEONCTL_VERSION}"

# yq (mikefarah, v4) reads cloud.yaml in setup-gcp.sh, teardown-gcp.sh and check-prereqs.sh. Ubuntu's apt "yq" is a
# different tool, so install the pinned release binary and verify its checksum (GitHub's published sha256).
YQ_VERSION=v4.54.3
case "$(uname -m)" in
  x86_64)        YQ_ARCH=amd64; YQ_SHA256=129534601871538efe0ba4c5e62a34fb1d5f469bcb975c4fddeb467d82974973 ;;
  aarch64|arm64) YQ_ARCH=arm64; YQ_SHA256=89f69310b61b68d1245065a1241d1fc843f7a36cd6103ffd77ad987613bd1b67 ;;
  *) echo "Unsupported architecture for yq: $(uname -m)" >&2; exit 1 ;;
esac
YQ_TMP=$(mktemp)
curl -fsSL -o "$YQ_TMP" "https://github.com/mikefarah/yq/releases/download/${YQ_VERSION}/yq_linux_${YQ_ARCH}"
echo "${YQ_SHA256}  ${YQ_TMP}" | sha256sum -c - >/dev/null || { echo "yq checksum mismatch" >&2; rm -f "$YQ_TMP"; exit 1; }
sudo install -m 0755 "$YQ_TMP" /usr/local/bin/yq
rm -f "$YQ_TMP"

# psql (PostgreSQL client): setup-gcp.sh --env gives each environment its own Neon role and databases through SQL
sudo apt-get update -qq
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends postgresql-client
sudo rm -rf /var/lib/apt/lists/*

echo "=== Verifying devcontainer tools ==="
echo ""

check() {
  local name="$1"
  local cmd="$2"
  if command -v "$name" >/dev/null 2>&1; then
    printf "  %-12s %s\n" "$name" "$(eval "$cmd" 2>&1 | head -1)"
  else
    printf "  %-12s MISSING\n" "$name"
    return 1
  fi
}

check gh        "gh --version"
check gcloud    "gcloud --version | head -1"
check terraform "terraform version | head -1"
check neonctl   "neonctl --version"
check docker    "docker --version"
check node      "node --version"
check java      "java -version"
check dotnet    "dotnet --version"
check pwsh      "pwsh --version"
check jq        "jq --version"
check yq        "yq --version"
check psql      "psql --version"
check claude    "claude --version"

echo ""
echo "=== Installing test prerequisites ==="
echo ""

# Chromium's OS libraries; each suite downloads the browser itself
(cd system-test/typescript && npx --yes playwright install-deps chromium)

# gh-optivem needs a GitHub login, so a fresh container installs it after `gh auth login`
if gh auth status >/dev/null 2>&1; then
  gh extension install optivem/gh-optivem || gh extension upgrade optivem/gh-optivem
else
  echo "  Skipped gh-optivem: run 'gh extension install optivem/gh-optivem' after 'gh auth login'"
fi

echo ""
echo "=== Next steps ==="
echo ""
echo "1. Authenticate:"
echo "     gh auth login"
echo "     gcloud auth login --no-launch-browser"
echo "     gcloud auth application-default login --no-launch-browser"
echo "     neonctl login   (only to deploy; or export NEON_API_KEY=<key>)"
echo ""
echo "2. Optional: Set up cloud infrastructure (GCP)"
echo "     cd terraform"
echo "     cp terraform.tfvars.example terraform.tfvars"
echo "     cd .."
echo "     ./setup-gcp.sh"
echo ""
echo "3. Or, run tests locally (no cloud setup needed):"
echo "     See: CONTRIBUTING.md (Running system tests)"
echo ""

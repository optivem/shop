#!/usr/bin/env bash
# This repo's own cloud session setup, drafted by /optivem:setup from its build files (optivem/claude-skills#712).
# The cloud environment's setup script runs it from the repo root through the plugin's scripts/cloud-setup.sh;
# edit and review it like code. The environment's network settings must allow: api.nuget.org archive.ubuntu.com builds.dotnet.microsoft.com dot.net nodejs.org registry.npmjs.org repo.maven.apache.org security.ubuntu.com.
set -euo pipefail

# The major versions come from the toolchains line of toolchains.yaml.
toolchain() {
  local version
  version=$(sed -nE "s/^toolchains:[[:space:]]*\{(.*[,[:space:]])?$1:[[:space:]]*([0-9]+).*\}.*/\2/p" toolchains.yaml)
  [ -n "$version" ] || { echo "cloud-setup: toolchains.yaml declares no $1 version; expected a line 'toolchains: {java: N, dotnet: N, node: N}'" >&2; return 1; }
  echo "$version"
}
java_version=$(toolchain java)
dotnet_version=$(toolchain dotnet)
node_version=$(toolchain node)

# dotnet
dotnet --list-sdks 2>/dev/null | grep -q "^$dotnet_version\." || { curl -fsSL https://dot.net/v1/dotnet-install.sh | bash -s -- --channel "$dotnet_version.0" --install-dir /usr/local/dotnet && ln -sf /usr/local/dotnet/dotnet /usr/local/bin/dotnet; }

# java
java -version 2>&1 | grep -q "version \"$java_version[\".]" || { apt-get update && apt-get install -y "openjdk-$java_version-jdk-headless"; }

# node
node --version 2>/dev/null | grep -q "^v$node_version\." || {
  node_archive=$(curl -fsSL "https://nodejs.org/dist/latest-v$node_version.x/SHASUMS256.txt" | grep -o "node-v[0-9.]*-linux-x64\.tar\.xz")
  curl -fsSL "https://nodejs.org/dist/latest-v$node_version.x/$node_archive" | tar -xJ -C /usr/local --strip-components=1
}

# docker: the repo has compose files, but Docker can't run in a cloud session; its system tests run in CI.

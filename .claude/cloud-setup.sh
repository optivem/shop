#!/usr/bin/env bash
# This repo's own cloud session setup, drafted by /optivem:setup from its build files (optivem/claude-skills#712).
# The cloud environment's setup script runs it from the repo root through the plugin's scripts/cloud-setup.sh;
# edit and review it like code. The environment's network settings must allow: api.nuget.org archive.ubuntu.com builds.dotnet.microsoft.com dot.net nodejs.org registry.npmjs.org repo.maven.apache.org security.ubuntu.com.
set -euo pipefail

# dotnet
command -v dotnet >/dev/null 2>&1 || { curl -fsSL https://dot.net/v1/dotnet-install.sh | bash -s -- --channel LTS --install-dir /usr/local/dotnet && ln -sf /usr/local/dotnet/dotnet /usr/local/bin/dotnet; }

# java
java -version 2>&1 | grep -q 'version "25[".]' || { apt-get update && apt-get install -y openjdk-25-jdk-headless; }

# node
command -v node >/dev/null 2>&1 || { curl -fsSL https://nodejs.org/dist/v22.11.0/node-v22.11.0-linux-x64.tar.xz | tar -xJ -C /usr/local --strip-components=1; }

# docker: the repo has compose files, but Docker can't run in a cloud session; its system tests run in CI.

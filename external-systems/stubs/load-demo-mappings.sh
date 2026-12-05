#!/usr/bin/env bash
# Loads the demo data in demo-mappings/ (products, a promotion, US/DE/GB tax rates, a fixed clock time)
# into a running WireMock stub, for a person or a tool that drives a stub-mode stack by hand
# (the k6 load test, the ZAP scan, a manual look at the UI).
#
# WireMock loads only mappings/ (the health checks and the product images), so in a test run a call
# that no test stubbed gets WireMock's 404. Tests stage everything they need themselves; never call
# this script before a system-test run.
#
# Usage: external-systems/stubs/load-demo-mappings.sh <stub base URL>
#   e.g. external-systems/stubs/load-demo-mappings.sh http://localhost:9112
set -euo pipefail

base_url="${1:?Usage: $0 <stub base URL, e.g. http://localhost:9112>}"
dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/demo-mappings"

# The stub container may still be starting.
for attempt in $(seq 1 30); do
  if curl -fsS -o /dev/null "${base_url}/__admin/mappings"; then
    break
  fi
  if [ "$attempt" -eq 30 ]; then
    echo "The stub at ${base_url} did not answer within 60 seconds." >&2
    exit 1
  fi
  sleep 2
done

for mapping in "$dir"/*.json; do
  curl -fsS -o /dev/null -X POST -H 'Content-Type: application/json' --data-binary "@${mapping}" \
    "${base_url}/__admin/mappings"
  echo "Loaded $(basename "$mapping")"
done

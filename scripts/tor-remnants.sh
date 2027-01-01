#!/usr/bin/env bash
set -euo pipefail

# Run after the Shroudly Android source is imported. This is a guardrail,
# not a substitute for reviewing every dependency and runtime code path.
ROOT="${1:-android}"
if [[ ! -d "$ROOT" ]]; then
  echo "Android source directory '$ROOT' does not exist yet." >&2
  exit 2
fi

# Search shipped source/config/assets, excluding this audit and legal/history
# documentation. Any hit must be reviewed and removed or explicitly allowlisted
# with a documented reason; do not make the check pass by hiding references.
if grep -RniE --exclude='tor-remnants.sh' --exclude-dir='.git' \
  --exclude='UPSTREAM.md' --exclude='ARCHITECTURE.md' \
  '(torproject|snowflake|lyrebird|libtor|torroute|torappslist|torapproved|torlastresort|torOwnBridges|usebridges|torrc)' \
  "$ROOT"; then
  echo "Potential Tor remnants found in Android source. Review and remove them." >&2
  exit 1
fi

echo "No known Tor identifiers found in $ROOT."

#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PROTON_ROOT="$REPO_ROOT/third_party/proton-protun"
LOCK_FILE="$PROTON_ROOT/Cargo.lock"
BACKUP=""

# This upstream revision has no Cargo.lock and its broad semver ranges now
# resolve incompatible pvpnclient / BoringTun / OS-interface releases.
# Resolve the versions that belong together, then restore any user lockfile.
if [[ -f "$LOCK_FILE" ]]; then
  BACKUP="$(mktemp)"
  cp "$LOCK_FILE" "$BACKUP"
fi
cleanup() {
  rm -f "$LOCK_FILE"
  if [[ -n "$BACKUP" ]]; then
    mv "$BACKUP" "$LOCK_FILE"
  fi
}
trap cleanup EXIT

cd "$PROTON_ROOT"
cargo update
cargo update -p pvpnclient --precise 1.5.1
# pvpnclient 1.5.1 requires proton-os-interface 0.3.x; keep BoringTun 3.0.2,
# which uses the same OS-interface generation. Older BoringTun 3.0.0 uses 0.2.x.
cargo tree -i proton-os-interface@0.3.11
if cargo tree -i proton-os-interface@0.2.7; then
  echo "Unexpected second proton-os-interface generation in the dependency graph." >&2
  exit 1
fi
cargo tree -d

cd "$PROTON_ROOT/vpn-core-android"
chmod +x gradlew
./gradlew --no-daemon -PprotunCoreVersionName=0.1.0 :vpn-core-rust:assembleRelease :vpn-core:assembleRelease

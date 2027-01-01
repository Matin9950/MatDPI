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
# Keep the Proton 1.5.x dependency family together: muon 2.4.1 and
# BoringTun 3.0.0 both use proton-os-interface 0.2.x.
cargo update -p proton-boringtun --precise 3.0.0
cargo update -p muon --precise 2.4.1
cargo tree -i proton-os-interface@0.2.7
if cargo tree -i proton-os-interface@0.3.11; then
  echo "Unexpected proton-os-interface 0.3.x dependency remains." >&2
  exit 1
fi
if cargo tree -i proton-os-interface@0.2.6; then
  cargo update -p proton-os-interface@0.2.6 --precise 0.2.7
fi
cargo tree -d

cd "$PROTON_ROOT/vpn-core-android"
chmod +x gradlew
./gradlew --no-daemon -PprotunCoreVersionName=0.1.0 :vpn-core-rust:assembleRelease :vpn-core:assembleRelease

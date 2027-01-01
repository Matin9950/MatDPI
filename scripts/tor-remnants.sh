#!/usr/bin/env bash
set -euo pipefail

ROOT="${1:-android}"
if [[ ! -d "$ROOT" ]]; then
  echo "Android source directory '$ROOT' does not exist; audit cannot run." >&2
  exit 2
fi

# This audit deliberately searches shipped sources, tests, resources, build
# files, generated data, and assets. Tor mentions in general project docs live
# outside the Android tree; Android-facing docs must be cleaned as well.
PATTERN='(^|[^[:alnum:]_])(tor|onion)([^[:alnum:]_]|$)|torproject|torroute|torask|tornotice|torappslist|torlastresort|torapproved|torownbridges|torinthisapk|tor_yes|toryes|tor_again|app-tor|libtor|liblyrebird|lyrebird|snowflake|obfs4|torrc'

failed=0

echo "[1/3] Checking Android file and directory names..."
if find "$ROOT" -type f -print | grep -Ei '(^|/)[^/]*(tor|onion|snowflake|lyrebird|obfs4)[^/]*$'; then
  echo "Tor-related file names remain." >&2
  failed=1
fi

echo "[2/3] Checking text sources, resources, tests, and build configuration..."
if grep -RInIE --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle \
  "$PATTERN" "$ROOT"; then
  echo "Tor-related text references remain." >&2
  failed=1
fi

echo "[3/3] Checking packaged/binary file strings..."
binary_count=0
while IFS= read -r -d '' file; do
  binary_count=$((binary_count + 1))
  if ! command -v strings >/dev/null 2>&1; then
    echo "The 'strings' utility is required to inspect binary files." >&2
    exit 2
  fi
  if strings -a "$file" | grep -Eiq "$PATTERN"; then
    echo "Tor-related string found in binary: $file" >&2
    failed=1
  fi
done < <(find "$ROOT" -type f \( -iname '*.so' -o -iname '*.aar' -o -iname '*.jar' -o -iname '*.apk' -o -iname '*.dex' -o -iname '*.zip' -o -iname '*.bin' \) -print0)

if [[ "$failed" -ne 0 ]]; then
  echo "Tor-remnant audit FAILED. Remove the remaining code/assets/dependencies and rerun." >&2
  exit 1
fi

echo "Tor-remnant audit passed for '$ROOT' (binary files inspected: $binary_count)."

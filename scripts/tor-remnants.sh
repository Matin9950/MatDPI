#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" -eq 0 ]]; then
  set -- android core
fi

CONTENT_PATTERN='(^|[^[:alnum:]_])(tor|onion)([^[:alnum:]_]|$)|torproject|torroute|torask|tornotice|torappslist|torlastresort|torapproved|torownbridges|torinthisapk|tor_yes|toryes|tor_again|tor-clear|app-tor|app-untor|conn_tor|conns_tor|appof_tor|libtor|liblyrebird|lyrebird|snowflake|bridgescan|bridgestore|obfs4|torrc'
FILE_NAME_PATTERN='(^|/)(Tor(Route|Ask|Notice|AppsList)[^/]*|Snowflake[^/]*|Bridge(Scan|Store)[^/]*|lib(tor|lyrebird)\.so|[^/]*(obfs4|torrc|onion)[^/]*)$'

failed=0
binary_count=0

for ROOT in "$@"; do
  if [[ ! -d "$ROOT" ]]; then
    echo "Required source directory '$ROOT' does not exist; audit cannot run." >&2
    exit 2
  fi

  echo "Auditing $ROOT..."

  echo "[1/3] Checking Tor-specific file names..."
  if find "$ROOT" -type f -print | grep -Ei "$FILE_NAME_PATTERN"; then
    echo "Tor-related file names remain under $ROOT." >&2
    failed=1
  fi

  echo "[2/3] Checking source, resources, tests, and build configuration..."
  if grep -RInIE --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle \
    "$CONTENT_PATTERN" "$ROOT"; then
    echo "Tor-related text references remain under $ROOT." >&2
    failed=1
  fi

  echo "[3/3] Checking packaged/binary file strings..."
  while IFS= read -r -d '' file; do
    binary_count=$((binary_count + 1))
    if ! command -v strings >/dev/null 2>&1; then
      echo "The 'strings' utility is required to inspect binary files." >&2
      exit 2
    fi
    if strings -a "$file" | grep -Eiq "$CONTENT_PATTERN"; then
      echo "Tor-related string found in binary: $file" >&2
      failed=1
    fi
  done < <(find "$ROOT" -type f \( -iname '*.so' -o -iname '*.a' -o -iname '*.o' -o -iname '*.aar' -o -iname '*.jar' -o -iname '*.apk' -o -iname '*.dex' -o -iname '*.zip' -o -iname '*.bin' \) -print0)
done

if [[ "$failed" -ne 0 ]]; then
  echo "Tor-remnant audit FAILED. Remove the remaining code/assets/dependencies and rerun." >&2
  exit 1
fi

echo "Tor-remnant audit passed for requested source roots. Binary files inspected: $binary_count."

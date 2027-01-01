#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" -gt 0 ]]; then
  ROOTS=("$@")
else
  ROOTS=(android core)
fi

PATTERN='(^|[^[:alnum:]_])(tor|onion)([^[:alnum:]_]|$)|torproject|torroute|torask|tornotice|torappslist|torlastresort|torapproved|torownbridges|torinthisapk|tor_yes|toryes|tor_again|tor-clear|app-tor|app-untor|conn_tor|conns_tor|appof_tor|libtor|liblyrebird|lyrebird|snowflake|obfs4|torrc'

failed=0
binary_count=0

for ROOT in "${ROOTS[@]}"; do
  if [[ ! -d "$ROOT" ]]; then
    echo "Required source directory '$ROOT' does not exist; audit cannot run." >&2
    exit 2
  fi

  echo "Auditing $ROOT..."

  echo "[1/3] Checking file names..."
  if find "$ROOT" -type f -print | grep -Ei '(^|/)(Tor(Route|Ask|Notice|AppsList)|Snowflake|Bridge(Scan|Store))([._-][^/]*)?(\\.[^/]*)?$|(^|/)lib(tor|lyrebird)\\.so$|(^|/)[^/]*(obfs4|torrc|onion)[^/]*
    echo "Tor-related file names remain under $ROOT." >&2
    failed=1
  fi

  echo "[2/3] Checking text, resources, tests, and build configuration..."
  if grep -RInIE --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle \
    "$PATTERN" "$ROOT"; then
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
    if strings -a "$file" | grep -Eiq "$PATTERN"; then
      echo "Tor-related string found in binary: $file" >&2
      failed=1
    fi
  done < <(find "$ROOT" -type f \( -iname '*.so' -o -iname '*.a' -o -iname '*.o' -o -iname '*.aar' -o -iname '*.jar' -o -iname '*.apk' -o -iname '*.dex' -o -iname '*.zip' -o -iname '*.bin' \) -print0)
done

if [[ "$failed" -ne 0 ]]; then
  echo "Tor-remnant audit FAILED. Remove the remaining code/assets/dependencies and rerun." >&2
  exit 1
fi

echo "Tor-remnant audit passed for: ${ROOTS[*]} (binary files inspected: $binary_count)."
; then
    echo "Tor-related file names remain under $ROOT." >&2
    failed=1
  fi

  echo "[2/3] Checking text, resources, tests, and build configuration..."
  if grep -RInIE --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle \
    "$PATTERN" "$ROOT"; then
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
    if strings -a "$file" | grep -Eiq "$PATTERN"; then
      echo "Tor-related string found in binary: $file" >&2
      failed=1
    fi
  done < <(find "$ROOT" -type f \( -iname '*.so' -o -iname '*.a' -o -iname '*.o' -o -iname '*.aar' -o -iname '*.jar' -o -iname '*.apk' -o -iname '*.dex' -o -iname '*.zip' -o -iname '*.bin' \) -print0)
done

if [[ "$failed" -ne 0 ]]; then
  echo "Tor-remnant audit FAILED. Remove the remaining code/assets/dependencies and rerun." >&2
  exit 1
fi

echo "Tor-remnant audit passed for: ${ROOTS[*]} (binary files inspected: $binary_count)."

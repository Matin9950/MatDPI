#!/usr/bin/env bash
set -euo pipefail

readonly TARGET_BRANCH="work/source-import-tor-cleanup"
readonly UPSTREAM_REPOSITORY="https://github.com/umutxyp/Shroudly.git"
readonly UPSTREAM_COMMIT="f1ea5579197ff7e25641c913223aac0697dd5bbf"

if [[ "${GITHUB_REF_NAME:-}" != "$TARGET_BRANCH" ]]; then
  echo "Refusing to import outside $TARGET_BRANCH." >&2
  exit 2
fi

if [[ -e android || -e core || -e package.json ]]; then
  echo "An Android/core source import already exists; refusing to overwrite it." >&2
  exit 2
fi

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

git clone --filter=blob:none --no-checkout "$UPSTREAM_REPOSITORY" "$tmp/upstream"
git -C "$tmp/upstream" fetch --no-tags --depth=1 origin "$UPSTREAM_COMMIT"
git -C "$tmp/upstream" checkout --detach FETCH_HEAD

actual="$(git -C "$tmp/upstream" rev-parse HEAD)"
if [[ "$actual" != "$UPSTREAM_COMMIT" ]]; then
  echo "Pinned upstream mismatch: expected $UPSTREAM_COMMIT, got $actual" >&2
  exit 3
fi

cp -a "$tmp/upstream/android" ./android
cp -a "$tmp/upstream/core" ./core
cp "$tmp/upstream/package.json" ./package.json
cp "$tmp/upstream/LICENSE" ./LICENSE-SHROUDLY-UPSTREAM

mkdir -p docs
cat > docs/UPSTREAM_IMPORT_PROVENANCE.md <<EOF
# Staged Android source import

- Upstream: https://github.com/umutxyp/Shroudly
- Pinned commit: `$UPSTREAM_COMMIT`
- Imported paths: `android/`, `core/`, root `package.json`
- Upstream license copied to: `LICENSE-SHROUDLY-UPSTREAM`

**This is a work branch, not a release-ready import.** Tor-related code and
references are intentionally still present in this raw source snapshot.
They must be removed from Android, native C, assets, build configuration,
tests and resources before the branch can be merged into `main`.

Do not build an APK from this staging snapshot. The import workflow performs
source transfer only.
EOF

git add android core package.json LICENSE-SHROUDLY-UPSTREAM docs/UPSTREAM_IMPORT_PROVENANCE.md
git -c user.name="github-actions[bot]" \
    -c user.email="41898282+github-actions[bot]@users.noreply.github.com" \
    commit -m "Import pinned Shroudly Android source for Tor cleanup"
git push origin "HEAD:$TARGET_BRANCH"

echo "Pinned source import committed to $TARGET_BRANCH."
echo "Tor cleanup is pending; this script does not build an APK."

#!/usr/bin/env bash
#
# Signs .aip files in place with signing/androidide.keystore, the key AndroidIDE
# itself is signed with. scripts/build-plugins.sh calls this for every plugin.
#
# AndroidIDE refuses to replace an installed plugin with one signed by another key,
# or with an unsigned one, so every build must use the same key.
#
# Usage:
#   ./scripts/sign-plugins.sh FILE.aip [FILE.aip ...]
#
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KEYSTORE="$REPO_ROOT/signing/androidide.keystore"

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
apksigner=""
if [ -n "$sdk" ] && [ -d "$sdk/build-tools" ]; then
    apksigner="$(find "$sdk/build-tools" -mindepth 2 -maxdepth 2 -name apksigner | sort -V | tail -n1)"
fi
[ -n "$apksigner" ] || apksigner="$(command -v apksigner || true)"
if [ -z "$apksigner" ]; then
    echo "Error: apksigner not found. Set ANDROID_HOME to an SDK that has build-tools." >&2
    exit 1
fi

for aip in "$@"; do
    # AndroidIDE's own minSdk, not the plugin's: apksigner drops the v2 signature for a
    # plugin with minSdk 28 or more, and Android 8 reads nothing newer.
    "$apksigner" sign --min-sdk-version 26 --ks "$KEYSTORE" --ks-key-alias androidide \
        --ks-pass pass:androidide --key-pass pass:androidide "$aip"
    "$apksigner" verify --min-sdk-version 26 "$aip"
    rm -f "$aip.idsig"
    echo "Signed $(basename "$aip")"
done

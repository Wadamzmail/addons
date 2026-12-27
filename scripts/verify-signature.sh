#!/usr/bin/env bash
#
# Fails unless each .aip given is signed with signing/androidide.keystore. A plugin gets
# that signature from signing/signing.gradle; one that does not apply it still builds, and
# AndroidIDE would then refuse to update it.
#
# Usage:
#   ./scripts/verify-signature.sh FILE.aip [FILE.aip ...]
#
set -euo pipefail

EXPECTED="aa0869c66066f1db43c63101b2289d2b04354faf6672c496a973ef8ff5fc87d9"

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
    # 26 is AndroidIDE's minSdk: the signature must be readable there, whatever the plugin's own minSdk.
    certs="$("$apksigner" verify --min-sdk-version 26 --print-certs "$aip" 2>&1 || true)"
    case "$certs" in
        *"certificate SHA-256 digest: $EXPECTED"*) echo "Signature OK: $(basename "$aip")" ;;
        *)
            echo "Error: $aip is not signed with signing/androidide.keystore. Does its build.gradle.kts apply signing/signing.gradle?" >&2
            exit 1
            ;;
    esac
done

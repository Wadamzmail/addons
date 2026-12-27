#!/usr/bin/env bash
#
# Asserts the build-provenance record inside the release .aip of each plugin
# directory given (repo-relative, e.g. plugins/AI-Core).
#
# The plugin builder writes assets/aip-build.properties into every .aip (see the
# Build provenance section of CLAUDE.md). Nothing in the Gradle build fails when
# that record is missing, truncated or unreadable — the archive still assembles
# either way — so a builder or asset-packaging regression would ship
# provenance-less artifacts and only be noticed once a crash report could no
# longer be traced to a commit. Every workflow that builds a .aip calls this,
# including the one that publishes to R2: the artifacts users install are the
# ones the record matters most for.
#
# Usage:
#   ./scripts/verify-provenance.sh plugins/AI-Core [plugins/...]
#
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"

if ! command -v unzip >/dev/null 2>&1; then
    echo "Error: unzip is required to verify the provenance record inside each built .aip." >&2
    exit 1
fi

REQUIRED_PROVENANCE_KEYS=(name version variant revision revision_source timestamp timestamp_source)

# A template addon ships a .ait, not a .aip (ADFA-6252). Its record sits at the archive
# root rather than under assets/ (a .ait has no assets/ directory), and the key set differs:
# there is no Android build `variant`, and no `libs_revision` because a template compiles
# against nothing. Everything else -- the required-key sweep, and the unknown/+dirty/wall-clock
# warnings -- means the same for either artifact.
REQUIRED_AIT_PROVENANCE_KEYS=(revision revision_source timestamp timestamp_source addon_id version)
AIT_PROVENANCE_ENTRY="ait-build.properties"

verify_ait_provenance() {
    local addon="$1" ait props key value revision revision_source timestamp_source

    ait="$REPO_ROOT/$addon/build/plugin/$(basename "$addon" | tr '[:upper:]' '[:lower:]').ait"
    if [ ! -f "$ait" ]; then
        # The publish workflow builds into dist/, not into the addon directory, so accept
        # either. Naming both paths matters: "no .ait" otherwise reads as a build failure
        # when it is only a different output directory.
        ait="$REPO_ROOT/dist/$(basename "$addon" | tr '[:upper:]' '[:lower:]').ait"
    fi
    if [ ! -f "$ait" ]; then
        echo "Error: $addon produced no .ait under build/plugin/ or dist/." >&2
        return 1
    fi

    if ! props="$(unzip -p "$ait" "$AIT_PROVENANCE_ENTRY" 2>/dev/null)" || [ -z "$props" ]; then
        echo "Error: $(basename "$ait") does not contain $AIT_PROVENANCE_ENTRY." >&2
        echo "       scripts/build-ait.sh either no longer writes the provenance record or no" >&2
        echo "       longer includes it in the archive." >&2
        return 1
    fi

    for key in "${REQUIRED_AIT_PROVENANCE_KEYS[@]}"; do
        value="$(printf '%s\n' "$props" | sed -n "s/^${key}=//p" | head -n1)"
        if [ -z "$value" ]; then
            echo "Error: $(basename "$ait") provenance record has no '$key' value." >&2
            printf '%s\n' "$props" | sed 's/^/       /' >&2
            return 1
        fi
    done

    revision="$(printf '%s\n' "$props" | sed -n 's/^revision=//p' | head -n1)"
    revision_source="$(printf '%s\n' "$props" | sed -n 's/^revision_source=//p' | head -n1)"
    timestamp_source="$(printf '%s\n' "$props" | sed -n 's/^timestamp_source=//p' | head -n1)"

    if [ "$revision" = "unknown" ] || [ "$revision_source" = "none" ]; then
        echo "Warning: $addon recorded revision=unknown — the .ait cannot be traced to a commit." >&2
    fi
    case "$revision" in
        *+dirty)
            echo "Warning: $addon was built from a dirty $addon/ directory, recorded as '$revision'." >&2
            ;;
    esac
    if [ "$timestamp_source" = "wall-clock" ]; then
        echo "Warning: $addon stamped a wall-clock timestamp — this .ait is not reproducible." >&2
    fi

    echo "  provenance: revision=$revision ($revision_source) timestamp_source=$timestamp_source"
}

verify_provenance() {
    local plugin="$1"
    local aip props key value revision revision_source timestamp_source recorded_libs
    local -a aips=()
    while IFS= read -r line; do
        aips+=("$line")
    # A pluginName rename leaves the old artifact behind — the builder copies to
    # <pluginName>.aip and never removes siblings — so picking one of several
    # would verify whichever sorts first, possibly a stale build.
    done < <(ls "$REPO_ROOT/$plugin"/build/plugin/*.aip 2>/dev/null | grep -v -- '-debug\.aip$' || true)

    if [ "${#aips[@]}" -eq 0 ]; then
        echo "Error: $plugin assembled no release .aip under build/plugin/." >&2
        return 1
    fi
    if [ "${#aips[@]}" -gt 1 ]; then
        echo "Error: $plugin has ${#aips[@]} release .aip files under build/plugin/; delete the stale ones and rebuild." >&2
        printf '       %s\n' "${aips[@]}" >&2
        return 1
    fi
    aip="${aips[0]}"

    if ! props="$(unzip -p "$aip" assets/aip-build.properties 2>/dev/null)" || [ -z "$props" ]; then
        echo "Error: $(basename "$aip") does not contain assets/aip-build.properties." >&2
        echo "       The builder in libs/gradle-plugin.jar either no longer generates the" >&2
        echo "       provenance record or no longer packages it as an asset." >&2
        return 1
    fi

    for key in "${REQUIRED_PROVENANCE_KEYS[@]}"; do
        value="$(printf '%s\n' "$props" | sed -n "s/^${key}=//p" | head -n1)"
        if [ -z "$value" ]; then
            echo "Error: $(basename "$aip") provenance record has no '$key' value." >&2
            printf '%s\n' "$props" | sed 's/^/       /' >&2
            return 1
        fi
    done

    revision="$(printf '%s\n' "$props" | sed -n 's/^revision=//p' | head -n1)"
    revision_source="$(printf '%s\n' "$props" | sed -n 's/^revision_source=//p' | head -n1)"
    timestamp_source="$(printf '%s\n' "$props" | sed -n 's/^timestamp_source=//p' | head -n1)"
    recorded_libs="$(printf '%s\n' "$props" | sed -n 's/^libs_revision=//p' | head -n1)"

    # libs_revision only exists because the caller exported PLUGIN_LIBS_REVISION,
    # so a mismatch means the export stopped reaching the build and every artifact
    # this run publishes has lost the pairing to the jars it compiled against.
    if [ -n "${PLUGIN_LIBS_REVISION:-}" ] && [ "$recorded_libs" != "$PLUGIN_LIBS_REVISION" ]; then
        echo "Error: $(basename "$aip") recorded libs_revision='$recorded_libs', expected '$PLUGIN_LIBS_REVISION'." >&2
        return 1
    fi

    # Warnings, not errors: both are legitimate outside CI (a checkout with no
    # .git, a machine with no git binary), but in a workflow run they mean the
    # artifact cannot be traced back or reproduced.
    if [ "$revision" = "unknown" ] || [ "$revision_source" = "none" ]; then
        echo "Warning: $plugin recorded revision=unknown — the .aip cannot be traced to a commit." >&2
    fi
    case "$revision" in
        *+dirty)
            echo "Warning: $plugin was built from a dirty $plugin/ directory, recorded as '$revision'." >&2
            echo "         Build-time downloads must land on gitignored paths, never on tracked files." >&2
            ;;
    esac
    if [ "$timestamp_source" = "wall-clock" ]; then
        echo "Warning: $plugin stamped a wall-clock timestamp — this .aip is not reproducible." >&2
    fi

    echo "  provenance: revision=$revision ($revision_source) libs_revision=${recorded_libs:-<unset>} timestamp_source=$timestamp_source"
}

if [ "$#" -eq 0 ]; then
    echo "Usage: $0 <plugin-dir> [plugin-dir...]" >&2
    exit 1
fi

for plugin in "$@"; do
    # templates.json is the same marker discover.py keys on, so the two agree on
    # what a template is without either restating the rule.
    if [ -f "$REPO_ROOT/$plugin/templates.json" ]; then
        verify_ait_provenance "$plugin"
    else
        verify_provenance "$plugin"
    fi
done

#!/usr/bin/env bash
#
# Rebuilds the libs/ jars (plugin-api, gradle-plugin, common, eventbus-events)
# and Code Together's shared.jar from the AndroidIDE repo. It builds no addon: to
# refresh the jars and then build plugins against them, run
# scripts/build-plugins.sh with --ref or --local, which calls this script first.
# Templates never need it.
#
# Usage:
#   ./scripts/update-libs.sh                        # clone/pull AndroidIDE into .cache/, build from dev
#   ./scripts/update-libs.sh --ref my-branch        # build from a different branch or tag
#   ./scripts/update-libs.sh --local ../AndroidIDE  # use an existing local checkout instead of cloning
#
set -euo pipefail

REPO_URL="https://github.com/Wadamzmail/AndroidIDE.git"
DEFAULT_REF="dev"

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LIBS_DIR="$REPO_ROOT/libs"
CACHE_DIR="$REPO_ROOT/.cache/AndroidIDE"

LOCAL_PATH=""
REF="$DEFAULT_REF"

while [ $# -gt 0 ]; do
    case "$1" in
        --local)
            LOCAL_PATH="${2:-}"
            if [ -z "$LOCAL_PATH" ]; then
                echo "Error: --local requires a path argument." >&2
                exit 1
            fi
            shift 2
            ;;
        --ref)
            REF="${2:-}"
            if [ -z "$REF" ]; then
                echo "Error: --ref requires a branch or tag argument." >&2
                exit 1
            fi
            shift 2
            ;;
        -h|--help)
            sed -n '2,13p' "$0"
            exit 0
            ;;
        *)
            echo "Error: unknown argument: $1" >&2
            exit 1
            ;;
    esac
done

if [ -n "$LOCAL_PATH" ]; then
    if [ ! -d "$LOCAL_PATH" ]; then
        echo "Error: --local path does not exist: $LOCAL_PATH" >&2
        exit 1
    fi
    ANDROIDIDE_PATH="$(cd "$LOCAL_PATH" && pwd)"
    echo "Using local AndroidIDE checkout: $ANDROIDIDE_PATH"
else
    mkdir -p "$(dirname "$CACHE_DIR")"
    if [ -d "$CACHE_DIR/.git" ]; then
        echo "Updating cached AndroidIDE checkout at $CACHE_DIR..."
        git -C "$CACHE_DIR" fetch --prune origin
    else
        echo "Cloning $REPO_URL into $CACHE_DIR (first run — this may take a while)..."
        git clone --filter=blob:none "$REPO_URL" "$CACHE_DIR"
    fi
    echo "Checking out ref: $REF"
    git -C "$CACHE_DIR" checkout "$REF"
    git -C "$CACHE_DIR" reset --hard "origin/$REF" 2>/dev/null || true
    git -C "$CACHE_DIR" submodule update --init --recursive
    ANDROIDIDE_PATH="$CACHE_DIR"
fi

if [ ! -f "$ANDROIDIDE_PATH/gradlew" ]; then
    echo "Error: $ANDROIDIDE_PATH does not contain a gradlew." >&2
    exit 1
fi

# common and eventbus-events are Android library modules without flavors; shared is
# a plain JVM library.
# Plugins compile against their classes only.
echo "Building plugin-api, common, eventbus-events and shared in $ANDROIDIDE_PATH..."
(cd "$ANDROIDIDE_PATH" && bash ./gradlew --console=plain :plugin-api:createPluginApiJar \
    :core:common:assembleRelease :event:eventbus-events:assembleRelease :utilities:shared:jar)

# plugin-builder lives in its own self-contained Gradle build under plugin-api/plugin-builder/.
# Despite the file ultimately landing in libs/ as gradle-plugin.jar, it is the plugin-builder
# module's output — the Gradle plugin (id: dev.mutwakil.androidide.plugins.build) that each
# plugin applies.
echo "Building plugin-builder jar in $ANDROIDIDE_PATH/plugin-api/plugin-builder..."
bash "$ANDROIDIDE_PATH/gradlew" -p "$ANDROIDIDE_PATH/plugin-api/plugin-builder" --console=plain jar

PLUGIN_API_SRC="$(ls "$ANDROIDIDE_PATH"/plugin-api/build/libs/plugin-api-*.jar 2>/dev/null | head -n1 || true)"
PLUGIN_BUILDER_SRC="$(ls "$ANDROIDIDE_PATH"/plugin-api/plugin-builder/build/libs/plugin-builder-*.jar 2>/dev/null | head -n1 || true)"

if [ -z "$PLUGIN_API_SRC" ] || [ ! -f "$PLUGIN_API_SRC" ]; then
    echo "Error: expected plugin-api jar not found under $ANDROIDIDE_PATH/plugin-api/build/libs/" >&2
    exit 1
fi
if [ -z "$PLUGIN_BUILDER_SRC" ] || [ ! -f "$PLUGIN_BUILDER_SRC" ]; then
    echo "Error: expected plugin-builder jar not found under $ANDROIDIDE_PATH/plugin-api/plugin-builder/build/libs/" >&2
    exit 1
fi

mkdir -p "$LIBS_DIR"
cp "$PLUGIN_API_SRC"     "$LIBS_DIR/plugin-api.jar"
cp "$PLUGIN_BUILDER_SRC" "$LIBS_DIR/gradle-plugin.jar"

copy_classes() { # module-dir destination
    local src="$ANDROIDIDE_PATH/$1/build/intermediates/aar_main_jar/release/syncReleaseLibJars/classes.jar"
    if [ ! -f "$src" ]; then
        echo "Error: expected $1 classes.jar not found: $src" >&2
        exit 1
    fi
    cp "$src" "$2"
}
copy_classes core/common "$LIBS_DIR/common.jar"
copy_classes event/eventbus-events "$LIBS_DIR/eventbus-events.jar"
# The jar name carries a version, and older builds stay beside it: take the newest.
cp "$(ls -t "$ANDROIDIDE_PATH"/utilities/shared/build/libs/shared-*.jar | head -n1)" "$REPO_ROOT/plugins/Code-Together/libs/shared.jar"

ANDROIDIDE_SHA="$(git -C "$ANDROIDIDE_PATH" rev-parse --short HEAD 2>/dev/null || echo unknown)"
echo ""
echo "Updated libs/ from AndroidIDE@$ANDROIDIDE_SHA"
for jar in plugin-api gradle-plugin common eventbus-events; do
    printf "  %-20s %s\n" "${jar}.jar" "$(du -h "$LIBS_DIR/${jar}.jar" | cut -f1)"
done

# The plugin builder records this in each .aip's assets/aip-build.properties as
# libs_revision. It cannot resolve the value itself -- the AndroidIDE checkout is
# outside the plugin build -- so without this a released plugin's own revision does
# not identify the plugin-api/gradle-plugin jars it was compiled against.
# scripts/build-plugins.sh reads this file and exports PLUGIN_LIBS_REVISION; a file
# rather than an export, because an export cannot reach the parent process. Not
# written when the sha is unknown, so the field is omitted rather than recorded as
# a guess. Resolved at 12 characters, the length the builder records `revision` at.
LIBS_REVISION_FILE="$REPO_ROOT/.cache/libs-revision"
rm -f "$LIBS_REVISION_FILE"
LIBS_REVISION="$(git -C "$ANDROIDIDE_PATH" rev-parse --short=12 HEAD 2>/dev/null || echo unknown)"
if [ "$LIBS_REVISION" != "unknown" ]; then
    mkdir -p "$(dirname "$LIBS_REVISION_FILE")"
    echo "$LIBS_REVISION" > "$LIBS_REVISION_FILE"
fi

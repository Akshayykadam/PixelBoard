#!/usr/bin/env bash
# ==============================================================================
# PixelBoard - Build & Patch Automation Script
# Maintainer: Akshay Kadam (@Akshayykadam)
# Repository: https://github.com/Akshayykadam/PixelBoard
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

if [[ "${1:-}" == "--verify-release" ]]; then
    shift
    exec python3 - "$@" <<'PIXELBOARD_RELEASE_CHECK'
"""Check production verification evidence against the candidate and GitHub's bug queue."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import ssl
import sys
from urllib.error import URLError
from urllib.request import Request, urlopen


REQUIRED_CHECKS = (
    "gradle-tests",
    "fresh-install",
    "upgrade",
    "rambler-dictation",
    "whatsapp-search",
    "clipboard",
    "keyboard-and-launcher",
)


def open_bugs(repository):
    headers = {"Accept": "application/vnd.github+json"}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    trust = ssl.get_default_verify_paths()
    system_bundle = Path("/etc/ssl/cert.pem")
    if not trust.cafile and not trust.capath and system_bundle.is_file():
        context = ssl.create_default_context(cafile=str(system_bundle))
    else:
        context = ssl.create_default_context()
    page = 1
    while True:
        url = (
            f"https://api.github.com/repos/{repository}/issues"
            f"?state=open&labels=bug&per_page=100&page={page}"
        )
        with urlopen(Request(url, headers=headers), timeout=20, context=context) as response:
            batch = json.load(response)
        if not isinstance(batch, list):
            raise ValueError("GitHub returned an invalid issues response")
        for issue in batch:
            if "pull_request" not in issue:
                yield issue["number"]
        if len(batch) < 100:
            return
        page += 1


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def has_text(value):
    return isinstance(value, str) and bool(value.strip())


def verify(apk, bundle, report, issue_numbers):
    problems = []
    for key, path in (("apk_sha256", apk), ("bundle_sha256", bundle)):
        if report.get(key) != sha256(path):
            problems.append(f"{path.name} differs from the artifact in the verification report")

    checks = report.get("checks", {})
    issues = report.get("issues", {})
    if not isinstance(checks, dict) or not isinstance(issues, dict):
        raise ValueError("checks and issues must be JSON objects")

    for check in REQUIRED_CHECKS:
        evidence = checks.get(check, {})
        if not isinstance(evidence, dict) or (
            evidence.get("status") != "passed" or not has_text(evidence.get("evidence"))
        ):
            problems.append(f"Missing passing evidence for {check}")

    issue_numbers = {str(number) for number in issue_numbers} | set(issues)
    for number in sorted(issue_numbers):
        entry = issues.get(number, {})
        if not isinstance(entry, dict) or (
            entry.get("status") not in {"verified", "deferred"}
            or not has_text(entry.get("evidence"))
        ):
            problems.append(f"Bug #{number} needs passing verification or an explicit deferral")
    return problems


def main():
    parser = argparse.ArgumentParser(prog="./build.sh --verify-release", description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("bundle", type=Path)
    parser.add_argument("report", type=Path)
    parser.add_argument("--repository", default="Akshayykadam/PixelBoard")
    args = parser.parse_args()
    if not all(part.replace("-", "").replace("_", "").replace(".", "").isalnum()
               for part in args.repository.split("/")) or args.repository.count("/") != 1:
        parser.error("--repository must be OWNER/REPO")

    try:
        report = json.loads(args.report.read_text(encoding="utf-8"))
        if not isinstance(report, dict):
            raise ValueError("verification report must be a JSON object")
        bugs = set(open_bugs(args.repository))
        problems = verify(args.apk, args.bundle, report, bugs)
    except (OSError, URLError, ValueError, KeyError, TypeError) as error:
        sys.exit(f"Release verification failed: {error}")

    if problems:
        sys.exit("Release verification failed:\n- " + "\n- ".join(problems))
    print(f"Release verification passed. Reviewed {len(bugs)} open GitHub bugs.")


if __name__ == "__main__":
    main()
PIXELBOARD_RELEASE_CHECK
fi

REBUILD_PATCH=false
INPUT_APK="input/gboard.apk"
if [[ -f "input/gboard-18.6.10-merged.apk" ]]; then
    INPUT_APK="input/gboard-18.6.10-merged.apk"
fi
for arg in "$@"; do
    case "$arg" in
        -r|--rebuild|--compile|-c)
            REBUILD_PATCH=true
            ;;
        -h|--help)
            echo "Usage: ./build.sh [options] [input.apk|input.apkm]"
            echo "Options:"
            echo "  -r, --rebuild    Recompile patch bundle from pixelboard-patches/ using Gradle"
            echo "  -h, --help       Show this help message"
            echo "  --verify-release APK MPP REPORT    Check the exact release artifacts, test evidence, and GitHub bugs"
            echo ""
            echo "By default, ./build.sh runs 100% offline using the pre-bundled patches/PixelBoard.mpp."
            exit 0
            ;;
        *)
            if [[ -f "$arg" ]]; then
                INPUT_APK="$arg"
            fi
            ;;
    esac
done

PATCH_VERSION=$(grep -E "^version\s*=" pixelboard-patches/gradle.properties | cut -d'=' -f2 | tr -d ' ')
MPP_PATH="patches/PixelBoard.mpp"

if [[ "$REBUILD_PATCH" == true ]] || [[ ! -f "$MPP_PATH" ]]; then
    echo "=== 🎹 Compiling PixelBoard Patch Bundle from Source ==="
    cd pixelboard-patches
    ./gradlew clean :patches:buildAndroid
    cd "$SCRIPT_DIR"

    COMPILED_MPP="pixelboard-patches/patches/build/libs/patches-${PATCH_VERSION}.mpp"
    if [[ ! -f "$COMPILED_MPP" ]]; then
        COMPILED_MPP=$(ls pixelboard-patches/patches/build/libs/patches-*.mpp 2>/dev/null | grep -v 'javadoc' | grep -v 'sources' | head -n 1)
    fi
    if [[ -z "${COMPILED_MPP:-}" ]] || [[ ! -f "$COMPILED_MPP" ]]; then
        echo "❌ Error: Patch bundle failed to build at pixelboard-patches/patches/build/libs/"
        exit 1
    fi
    mkdir -p patches
    cp "$COMPILED_MPP" "$MPP_PATH"
    if [[ -n "${PATCH_VERSION:-}" ]]; then
        cp "$COMPILED_MPP" "patches/patches-${PATCH_VERSION}.mpp"
    fi
    echo "✅ Patch bundle compiled & synced to: $MPP_PATH"
else
    echo "📦 Using local patch bundle: $MPP_PATH (100% offline)"
fi

# Check for Java 21 to run patcher.jar
JAVA_BIN=""
for candidate in \
    "${JAVA_HOME:-}/bin/java" \
    "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" \
    "/opt/homebrew/opt/openjdk@21/bin/java" \
    /opt/homebrew/Cellar/openjdk@21/*/libexec/openjdk.jdk/Contents/Home/bin/java \
    "/opt/homebrew/opt/openjdk/bin/java" \
    "$(/usr/libexec/java_home -v 21 2>/dev/null)/bin/java" \
    "$(which java 2>/dev/null)"; do
    if [[ -x "$candidate" ]]; then
        candidate_ver=$("$candidate" -version 2>&1 | awk -F '"' '/version/ {print $2}' | cut -d'.' -f1)
        if [[ "$candidate_ver" -ge 21 ]]; then
            JAVA_BIN="$candidate"
            break
        fi
    fi
done

if [[ -z "$JAVA_BIN" ]]; then
    echo "⚠️ Note: patcher.jar requires Java 21+."
    echo "   Please install Java 21 (e.g. 'brew install openjdk@21') or specify JAVA_HOME."
    exit 1
fi
echo "☕ Using Java 21+: $JAVA_BIN"

if [[ ! -f "$INPUT_APK" ]]; then
    echo "⚠️ Note: Place stock Gboard APK at $INPUT_APK to generate output APK."
    exit 0
fi

echo "=== 🔨 Applying Patches to $INPUT_APK ==="
mkdir -p output
mkdir -p tools/patcher-data

KEYSTORE_PATH="${PIXELBOARD_KEYSTORE_PATH:-tools/patcher-data/pixelboard.keystore}"
KEYSTORE_ALIAS="${PIXELBOARD_KEYSTORE_ALIAS:-pixelboard}"
KEYSTORE_PASSWORD="${PIXELBOARD_KEYSTORE_PASSWORD:-}"
KEY_PASSWORD="${PIXELBOARD_KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
LOCAL_KEYSTORE_PASSWORD_FILE="tools/patcher-data/.keystore-password"

if [[ ! -f "$KEYSTORE_PATH" ]]; then
    if [[ "$KEYSTORE_PATH" != "tools/patcher-data/pixelboard.keystore" ]]; then
        echo "❌ Error: Configured PIXELBOARD_KEYSTORE_PATH not found: $KEYSTORE_PATH"
        exit 1
    fi
    if [[ -z "$KEYSTORE_PASSWORD" ]]; then
        KEYSTORE_PASSWORD=$(python3 -c 'import secrets; print(secrets.token_urlsafe(24))')
        KEY_PASSWORD="$KEYSTORE_PASSWORD"
        umask 077
        printf '%s' "$KEYSTORE_PASSWORD" > "$LOCAL_KEYSTORE_PASSWORD_FILE"
    fi
    echo "🔑 Generating local development keystore at $KEYSTORE_PATH..."
    keytool -genkeypair \
        -keystore "$KEYSTORE_PATH" \
        -alias "$KEYSTORE_ALIAS" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -storepass "$KEYSTORE_PASSWORD" \
        -keypass "$KEY_PASSWORD" \
        -dname "CN=PixelBoard Dev, OU=PixelBoard, O=PixelBoard, L=Unknown, ST=Unknown, C=US" \
        >/dev/null 2>&1
elif [[ -z "$KEYSTORE_PASSWORD" ]]; then
    if [[ "$KEYSTORE_PATH" == "tools/patcher-data/pixelboard.keystore" ]] && [[ -f "$LOCAL_KEYSTORE_PASSWORD_FILE" ]]; then
        KEYSTORE_PASSWORD=$(cat "$LOCAL_KEYSTORE_PASSWORD_FILE")
        KEY_PASSWORD="${PIXELBOARD_KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
    else
        echo "❌ Error: Set PIXELBOARD_KEYSTORE_PASSWORD (and PIXELBOARD_KEY_PASSWORD if different) to sign with $KEYSTORE_PATH."
        exit 1
    fi
fi

BUILD_STAGE=$(mktemp -d "$SCRIPT_DIR/output/.pixelboard-build.XXXXXX")
trap 'rm -rf "$BUILD_STAGE"' EXIT

if [[ "$INPUT_APK" == *.apkm ]]; then
    if [[ ! -f tools/APKEditor.jar ]]; then
        echo "APKEditor is required to merge .apkm files. Place APKEditor.jar in tools/."
        exit 1
    fi
    # APKEditor extracts beside the archive, so give it a copy in our build directory.
    cp "$INPUT_APK" "$BUILD_STAGE/input.apkm"
    "$JAVA_BIN" -jar tools/APKEditor.jar m \
        -i "$BUILD_STAGE/input.apkm" \
        -o "$BUILD_STAGE/merged.apk" \
        -validate-modules
    if [[ ! -s "$BUILD_STAGE/merged.apk" ]]; then
        echo "Failed to merge $INPUT_APK."
        exit 1
    fi
    INPUT_APK="$BUILD_STAGE/merged.apk"
fi

SIGNING_CERTIFICATE_SHA256=$(
    "$(dirname "$JAVA_BIN")/keytool" -exportcert \
        -keystore "$KEYSTORE_PATH" -alias "$KEYSTORE_ALIAS" -storepass "$KEYSTORE_PASSWORD" |
        python3 -c 'import hashlib, sys; print(hashlib.sha256(sys.stdin.buffer.read()).hexdigest())'
)
python3 - options.json "$BUILD_STAGE/options.json" "$SIGNING_CERTIFICATE_SHA256" <<'PY'
import json
import sys

source, output, digest = sys.argv[1:]
with open(source) as file:
    profiles = json.load(file)
for profile in profiles:
    patch = profile["patches"].get("Package Rename")
    if patch is not None:
        patch.setdefault("options", {})["signing_certificate_sha256"] = digest
with open(output, "w") as file:
    json.dump(profiles, file)
PY

# The updater downloads APKs signed with the official release certificate.
# Pass PIXELBOARD_RELEASE_CERTIFICATE_SHA256 in CI/release builds for your rotated release key.
PIXELBOARD_RELEASE_CERTIFICATE_SHA256="${PIXELBOARD_RELEASE_CERTIFICATE_SHA256:-}"
INCLUDE_UPDATER=false
if [[ -n "$PIXELBOARD_RELEASE_CERTIFICATE_SHA256" ]] && [[ "$SIGNING_CERTIFICATE_SHA256" == "$PIXELBOARD_RELEASE_CERTIFICATE_SHA256" ]]; then
    INCLUDE_UPDATER=true
fi

"$JAVA_BIN" "-Dpixelboard.includeUpdater=$INCLUDE_UPDATER" -jar tools/patcher.jar patch \
    --patches="$MPP_PATH" \
    --options-file="$BUILD_STAGE/options.json" \
    --striplibs=arm64-v8a \
    --signer="PixelBoard" \
    --keystore="$KEYSTORE_PATH" \
    --keystore-password="$KEYSTORE_PASSWORD" \
    --keystore-entry-alias="$KEYSTORE_ALIAS" \
    --keystore-entry-password="$KEY_PASSWORD" \
    --temporary-files-path="tools/patcher-data/tmp" \
    -o="$BUILD_STAGE/PixelBoard.apk" \
    -r="$BUILD_STAGE/patching-result.json" \
    "$INPUT_APK"

python3 - "$BUILD_STAGE/patching-result.json" <<'PY'
import json
import sys

with open(sys.argv[1]) as file:
    result = json.load(file)
required = {"Advanced Voice Typing", "AI Writing Tools", "Package Rename"}
applied = {patch["name"] for patch in result["appliedPatches"]}
missing = required - applied
if missing or result["failedPatches"] or not all(step["success"] for step in result["patchingSteps"]):
    sys.exit(
        f"PixelBoard patching failed for {result['packageVersion']}. "
        f"Required patches missing: {', '.join(sorted(missing)) or 'none'}."
    )
PY

PIXELBOARD_KEYSTORE_ALIAS="$KEYSTORE_ALIAS" \
PIXELBOARD_KEYSTORE_PASSWORD="$KEYSTORE_PASSWORD" \
PIXELBOARD_KEY_PASSWORD="$KEY_PASSWORD" \
python3 tools/sanitize_apk_resources.py "$BUILD_STAGE/PixelBoard.apk" "$INPUT_APK" "$KEYSTORE_PATH"
mv "$BUILD_STAGE/PixelBoard.apk" output/PixelBoard.apk
mv "$BUILD_STAGE/patching-result.json" output/patching-result.json

if [[ -f "output/patching-result.json" ]]; then
    GBOARD_VER=$(grep -o '"packageVersion":"[^"]*"' output/patching-result.json | cut -d'"' -f4 | cut -d'-' -f1)
    GBOARD_SHORT_VER=$(echo "$GBOARD_VER" | cut -d'.' -f1-3)
    if [[ -n "$GBOARD_VER" ]]; then
        cp output/PixelBoard.apk "output/PixelBoard-${GBOARD_VER}.apk"
        echo "📦 Versioned APK saved to: output/PixelBoard-${GBOARD_VER}.apk"
    fi
    if [[ -n "$GBOARD_SHORT_VER" ]] && [[ "$GBOARD_SHORT_VER" != "$GBOARD_VER" ]]; then
        cp output/PixelBoard.apk "output/PixelBoard-${GBOARD_SHORT_VER}.apk"
        echo "📦 Short-versioned APK saved to: output/PixelBoard-${GBOARD_SHORT_VER}.apk"
    fi
fi
if [[ -n "${PATCH_VERSION:-}" ]]; then
    cp output/PixelBoard.apk "output/PixelBoard-${PATCH_VERSION}.apk"
fi

echo "🎉 Successfully built output/PixelBoard.apk!"

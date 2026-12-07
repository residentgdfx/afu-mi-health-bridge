#!/usr/bin/env bash
# Build without Gradle. Requires JDK 17+, Android Platform 35, Build Tools 35 and zip.
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${sdk:?Set ANDROID_SDK_ROOT to your Android SDK installation}"
: "${APKSIGNER_KEYSTORE:?Set APKSIGNER_KEYSTORE to your local signing keystore}"
: "${APKSIGNER_KEY_ALIAS:?Set APKSIGNER_KEY_ALIAS to your key alias}"
: "${APKSIGNER_PASSWORD_FILE:?Set APKSIGNER_PASSWORD_FILE (first line is the keystore password)}"
tools="${ANDROID_BUILD_TOOLS_DIR:-$sdk/build-tools/35.0.0}"
platform="$sdk/platforms/android-35/android.jar"
[[ -r "$platform" && -x "$tools/aapt2" ]] || { echo "Android SDK Platform 35/Build Tools 35 not found." >&2; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" build
mapfile -d '' sources < <(find src/main/java -name '*.java' -print0 | sort -z)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 17 -target 17 -cp "$platform" -d "$tmp/classes" "${sources[@]}"
java -m jdk.jartool/sun.tools.jar.Main cf "$tmp/classes.jar" -C "$tmp/classes" .
"$tools/d8" --min-api 34 --lib "$platform" --output "$tmp/dex" "$tmp/classes.jar"
"$tools/aapt2" link --manifest src/main/AndroidManifest.xml -I "$platform" -o "$tmp/unsigned.apk"
(cd "$tmp/dex" && zip -q -j "$tmp/unsigned.apk" classes*.dex)
"$tools/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$APKSIGNER_KEYSTORE" --ks-key-alias "$APKSIGNER_KEY_ALIAS" \
  --ks-pass "file:$APKSIGNER_PASSWORD_FILE" --out build/afu-weight-bridge.apk "$tmp/aligned.apk"
"$tools/apksigner" verify --verbose build/afu-weight-bridge.apk
"$tools/aapt2" dump badging build/afu-weight-bridge.apk | grep -E "^package:|^sdkVersion:|^targetSdkVersion:|^launchable-activity"

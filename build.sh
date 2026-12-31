#!/usr/bin/env bash
# Package the native Android game with standard Android SDK tools.
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Library/Android/sdk"}}
tools="$sdk/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"
platform="$sdk/platforms/android-35/android.jar"
if [[ ! -x "$tools/aapt2" || ! -f "$platform" ]]; then
    echo "Set ANDROID_HOME and install platforms;android-35 and build-tools;35.0.0" >&2
    exit 1
fi
mkdir -p build
work=$(mktemp -d "$PWD/build/android.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{gen,classes,dex}
"$tools/aapt2" compile --dir res -o "$work/res.zip"
"$tools/aapt2" link -o "$work/base.apk" -I "$platform" --manifest AndroidManifest.xml \
    --java "$work/gen" -A assets -0 webp "$work/res.zip"
source android/dependencies.sh
javac -Werror -Xlint:all,-options -classpath "$proto:$ws:$platform" -encoding UTF-8 -proc:none --release 8 \
    -d "$work/classes" core/*.java android/com/steeloutpost/*/*.java "$work/gen/outpost/Relay.java" \
    "$work/gen/in/makesomething/steeloutpost/R.java"
jar cf "$work/game.jar" -C "$work/classes" .
"$tools/d8" --release --min-api 23 --lib "$platform" --output "$work/dex" "$work/game.jar" "$proto" "$ws"
(cd "$work/dex" && zip -q -X -0 "$work/base.apk" classes*.dex)
"$tools/zipalign" -f 4 "$work/base.apk" build/SteelOutpost-unsigned.apk
"$tools/zipalign" -c 4 build/SteelOutpost-unsigned.apk
echo "Built build/SteelOutpost-unsigned.apk"

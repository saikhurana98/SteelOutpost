#!/usr/bin/env bash
# Release credentials stay on the maintainer's machine.
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Library/Android/sdk"}}
tools="$sdk/build-tools/${BUILD_TOOLS_VERSION:-35.0.0}"
keys=${OUTPOST_KEYS:-"$HOME/.local/share/steeloutpost/signing"}
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]
file=SteelOutpost-$version.apk
./build.sh
"$tools/apksigner" sign --ks "$keys/release.p12" --ks-key-alias steeloutpost \
    --ks-pass "file:$keys/password" --v4-signing-enabled false \
    --out "build/$file" build/SteelOutpost-unsigned.apk
"$tools/apksigner" verify --verbose --print-certs "build/$file"
"$tools/zipalign" -c 4 "build/$file"
(cd build && shasum -a 256 "$file" > "$file.sha256" && shasum -a 256 -c "$file.sha256")

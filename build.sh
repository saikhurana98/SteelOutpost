#!/bin/bash
set -euo pipefail; cd "$(dirname "$0")"; J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build; mkdir -p build/gen build/cls
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $J
javac -nowarn -source 8 -target 8 -bootclasspath $J -d build/cls core/*.java $(find android build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=23 --output=build/classes.dex build/cls
aapt package -f -0 webp -A assets -M AndroidManifest.xml -S res -I $J -F build/u.apk
(cd build && aapt add u.apk classes.dex >/dev/null)
zipalign -f 4 build/u.apk build/a.apk
echo "Unsigned APK: build/a.apk. Sign with your own Android key."

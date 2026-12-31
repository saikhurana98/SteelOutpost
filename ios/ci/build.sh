#!/bin/bash
# Run from a checkout or an isolated source snapshot. No downloaded app binaries.
set -euo pipefail
base="$HOME/Library/Application Support/SteelOutpostBuilder"
export PATH="$base/maven/bin:/opt/homebrew/opt/node@24/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
if [[ -z "${JAVA_HOME:-}" && -d /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ]]; then
  export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
if [[ -z "${DEVELOPER_DIR:-}" ]]; then
  developer=$(xcode-select -p 2>/dev/null || true)
  if [[ ! -x "$developer/usr/bin/xcodebuild" ]]; then
    developer=/Applications/Xcode.app/Contents/Developer
  fi
  export DEVELOPER_DIR="$developer"
fi
check_xcode() {
  [[ -x "$DEVELOPER_DIR/usr/bin/xcodebuild" ]] || { echo "Full Xcode required at $DEVELOPER_DIR"; return 1; }
  xcodebuild -version && xcrun --sdk iphonesimulator --show-sdk-path &&
    xcrun --sdk iphoneos --show-sdk-path && xcodebuild -checkFirstLaunchStatus
}
check_xcode || { echo "Install Xcode and complete first launch with iOS support." >&2; exit 1; }
if [[ "${1:-}" == --check ]]; then exit 0; fi
[[ -f ios/SteelOutpost.xcodeproj/project.pbxproj && -f pom.xml ]] || {
  echo "Run ios/ci/build.sh from the project root." >&2; exit 1;
}
case "${1:-}" in
  --offline) npm ci --offline --ignore-scripts --no-fund --no-audit; mvn -o -B -ntp clean package ;;
  "") npm ci --prefer-offline --ignore-scripts --no-fund --no-audit; mvn -B -ntp clean package ;;
  *) echo "Usage: ios/ci/build.sh [--check|--offline]" >&2; exit 2 ;;
esac
for file in classes.wasm protobuf.min.js index.html rooms.js; do test -s "target/web/$file"; done
for sdk in iphonesimulator iphoneos; do
  if [[ "$sdk" == iphonesimulator ]]; then
    platform="iOS Simulator"
    config=Debug
  else
    platform=iOS
    config=Release
  fi
  xcodebuild -project ios/SteelOutpost.xcodeproj -scheme SteelOutpost \
    -configuration "$config" -destination "generic/platform=$platform" \
    -derivedDataPath "$PWD/target/ios" -disableAutomaticPackageResolution \
    "SWIFT_ACTIVE_COMPILATION_CONDITIONS=\$(inherited) SIDELOAD_UPDATES" SWIFT_TREAT_WARNINGS_AS_ERRORS=YES CODE_SIGNING_ALLOWED=NO clean build
  app="target/ios/Build/Products/$config-$sdk/SteelOutpost.app"
  test -x "$app/SteelOutpost"
  xcrun lipo "$app/SteelOutpost" -verify_arch arm64
  cmp target/web/classes.wasm "$app/web/classes.wasm"
  if [[ "$sdk" == iphonesimulator ]]; then
    codesign --force --sign - --timestamp=none "$app"
    codesign --verify --strict "$app"
    ditto -c -k --keepParent "$app" target/SteelOutpost-simulator.zip
  else
    ditto -c -k --keepParent "$app" target/SteelOutpost-iphoneos-unsigned.zip
  fi
done

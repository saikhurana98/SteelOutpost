#!/bin/bash
# Local launchd job. Process a snapshot queued by a trusted local checkout.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
base="$PWD"
[[ -f request ]] || exit 0
read -r rev < request
[[ "$rev" =~ ^[a-f0-9]{40}$ && -f "queue/$rev.tar" ]] || exit 1
[[ ! -f "out/$rev.zip" ]] || exit 0
exec >> "logs/$rev.log" 2>&1
status() { echo "$(date -u '+%FT%TZ') $rev $*" | tee "$base/status"; }
trap 'status "failed at line $LINENO, see logs/$rev.log"' ERR
export PATH="$base/maven/bin:/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
if [[ ! -s "work/$rev/target/web/classes.wasm" || ! -f "work/$rev/ready" ]]; then
  status "building WebAssembly and checking Swift"
  mkdir -p "work/$rev"
  cd "work/$rev"
  tar -xf "$base/queue/$rev.tar"
  npm ci --ignore-scripts --no-audit --no-fund
  mvn -B -ntp clean package
  test -s target/web/protobuf.min.js
  swiftc -swift-version 5 -typecheck ios/App/BundleServer.swift
  touch ready
  cd "$base"
fi
export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
cd "work/$rev"
if [[ -x "$DEVELOPER_DIR/usr/bin/xcodebuild" ]] && xcrun --sdk iphonesimulator --show-sdk-path && xcodebuild -checkFirstLaunchStatus; then
  status "building iOS Simulator with Xcode"
  xcodebuild -project ios/SteelOutpost.xcodeproj -scheme SteelOutpost \
    -destination 'generic/platform=iOS Simulator' -derivedDataPath "$base/derived" CODE_SIGNING_ALLOWED=NO build
  app="$base/derived/Build/Products/Debug-iphonesimulator/SteelOutpost.app"
  method="Xcode"
else
  # A locally approved simulator executable is reusable only for identical native inputs.
  unset DEVELOPER_DIR
  native="$base/template"
  if [[ ! -x "$native/SteelOutpost.app/SteelOutpost" ]] ||
      ! diff -qr ios/App "$native/App" || ! diff -qr ios/SteelOutpost.xcodeproj "$native/SteelOutpost.xcodeproj" ||
      ! cmp -s ios/project.yml "$native/project.yml"; then
    grep -q "$rev waiting" "$base/status" 2>/dev/null || status "waiting for Xcode with iOS support and first launch"
    exit 0
  fi
  status "assembling local game with matching simulator executable"
  app="$PWD/target/SteelOutpost.app"
  ditto "$native/SteelOutpost.app" "$app"
  ditto target/web "$app/web"
  codesign --force --sign - --timestamp=none "$app"
  codesign --verify --strict "$app"
  method="cached simulator executable"
fi
test -s "$app/web/classes.wasm"
ditto -c -k --keepParent "$app" "$base/out/$rev.tmp.zip"
cd "$base"
mv "out/$rev.tmp.zip" "out/$rev.zip"
ln -sfn "$rev.zip" out/latest.zip
status "built out/$rev.zip ($method)"
# Keep the newest five successful workspaces and source archives.
for old in $(ls -t out/*.zip | grep -E '^out/[0-9a-f]{40}\.zip$' | tail -n +6); do
  id=$(basename "$old" .zip)
  [[ "$id" != "$rev" ]] || continue
  rm -rf "work/$id"
  rm -f "$old" "queue/$id.tar" "logs/$id.log"
done

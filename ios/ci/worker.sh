#!/bin/bash
# Local launchd job. Process a snapshot queued by a trusted local checkout.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
base="$PWD"
[[ -f request ]] || exit 0
read -r rev < request
[[ "$rev" =~ ^[a-f0-9]{40}$ && -f "queue/$rev.tar" ]] || exit 1
# Only a completed source build can satisfy a request. A forced queue updates its timestamp.
stamp="out/$rev.local"
if [[ -s "out/$rev.zip" && -s "out/$rev-iphoneos-unsigned.zip" && "$stamp" -nt request && "$stamp" -nt build.sh ]]; then exit 0; fi
export PATH="/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
status() { echo "$(date -u '+%FT%TZ') $rev $*" | tee "$base/status"; }
on_ac() {
  local power
  power=$(/usr/bin/pmset -g batt) && [[ "$power" == *"'AC Power'"* ]]
}
ready() {
  if ! on_ac; then
    status "waiting for AC power"
    return 1
  fi
  if ! /usr/bin/curl -qfsS --max-time 8 --output /dev/null https://registry.npmjs.org/-/ping; then
    status "waiting for network"
    return 1
  fi
}
# Never start the compiler or even run Xcode preflight on battery.
ready || exit 0
if ! ./build.sh --check >logs/preflight.log 2>&1; then
  reason="Xcode and iOS SDKs"
  if grep -qi 'license' logs/preflight.log; then
    reason="the Xcode license to be accepted on this Mac"
  elif grep -q '^Xcode ' logs/preflight.log; then
    reason="Xcode first launch and iOS support"
  fi
  grep -Fq "$rev waiting for $reason" status 2>/dev/null || status "waiting for $reason"
  exit 0
fi
# Don't spin on a compiler error every two minutes. A new request retries it.
if [[ "logs/$rev.failed" -nt request && "logs/$rev.failed" -nt build.sh ]]; then exit 1; fi
exec >> "logs/$rev.log" 2>&1
trap 'touch "$base/logs/$rev.failed"; status "failed at line $LINENO, see logs/$rev.log"' ERR
status "building Swift and WebAssembly locally"
src=$(mktemp -d "$base/work/$rev.XXXXXXXX")
trap 'rm -rf "$src"' EXIT
tar -xf "queue/$rev.tar" -C "$src"
cd "$src"
# Put the compiler and its children in a separate process group.
set -m
"$base/build.sh" &
builder=$!
last_check=$SECONDS
while kill -0 "$builder" 2>/dev/null; do
  sleep 2
  kill -0 "$builder" 2>/dev/null || break
  if ! on_ac; then
    status "waiting for AC power"
  elif (( SECONDS - last_check < 30 )); then
    continue
  elif ready; then
    last_check=$SECONDS
    continue
  fi
  if kill -0 "$builder" 2>/dev/null; then
    kill -TERM -- "-$builder" 2>/dev/null || true
    wait "$builder" || true
    exit 0
  fi
done
if ! wait "$builder"; then
  ready || exit 0
  touch "$base/logs/$rev.failed"
  status "build failed, see logs/$rev.log"
  exit 1
fi
set +m
cd "$base"
mv "$src/target/SteelOutpost-simulator.zip" "out/$rev.zip"
mv "$src/target/SteelOutpost-iphoneos-unsigned.zip" "out/$rev-iphoneos-unsigned.zip"
ln -sfn "$rev-iphoneos-unsigned.zip" out/latest-iphoneos-unsigned.zip
touch "$stamp"
ln -sfn "$rev.zip" out/latest.zip
status "built out/$rev.zip locally and verified the unsigned device build"
# Only revision-named zip files in the private output directory are candidates.
# shellcheck disable=SC2012
while IFS= read -r old; do
  id=$(basename "$old" .zip)
  [[ "$id" != "$rev" ]] || continue
  rm -rf "work/$id"
  rm -f "$old" "out/$id-iphoneos-unsigned.zip" "out/$id.local" "queue/$id.tar" "logs/$id.log" "logs/$id.failed"
done < <(ls -1t out/*.zip | awk '/^out\/[0-9a-f]{40}\.zip$/ && ++n > 5')

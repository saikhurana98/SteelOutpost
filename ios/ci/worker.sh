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
"$base/build.sh"
cd "$base"
mv "$src/target/SteelOutpost-simulator.zip" "out/$rev.zip"
mv "$src/target/SteelOutpost-iphoneos-unsigned.zip" "out/$rev-iphoneos-unsigned.zip"
ln -sfn "$rev-iphoneos-unsigned.zip" out/latest-iphoneos-unsigned.zip
touch "$stamp"
ln -sfn "$rev.zip" out/latest.zip
status "built out/$rev.zip locally and verified the unsigned device build"
# Keep the newest five successful workspaces and source archives.
for old in $(ls -t out/*.zip | grep -E '^out/[0-9a-f]{40}\.zip$' | tail -n +6); do
  id=$(basename "$old" .zip)
  [[ "$id" != "$rev" ]] || continue
  rm -rf "work/$id"
  rm -f "$old" "out/$id-iphoneos-unsigned.zip" "out/$id.local" "queue/$id.tar" "logs/$id.log" "logs/$id.failed"
done

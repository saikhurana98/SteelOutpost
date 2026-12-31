#!/usr/bin/env bash
# Always use disposable state and loopback, even from a deployment shell.
set -euo pipefail
cd "$(dirname "$0")/.."
test -s target/web/classes.wasm || { echo "Run mvn -B -ntp clean package first" >&2; exit 1; }
unset PUBLIC_ORIGIN TRUSTED_PROXY NETWORK_MODE GAME_URL LAN WEBKIT FULL_GRACE
export BIND=127.0.0.1
suite=${1:-all}
case "$suite" in
  game|all)
    tools/check-java.sh integration
    node web/rooms.test.mjs
    ;;
  browser) ;;
  *) exit 2 ;;
esac

ROOM_DIR=$(mktemp -d)
export ROOM_DIR PORT=18830 LAN_PORT=18831
if [[ "$suite" == browser ]]; then export PORT=18832 LAN_PORT=18833; fi
node web/server.mjs >"$ROOM_DIR/server.log" 2>&1 &
relay=$!
cleanup() {
  kill "$relay" 2>/dev/null || true
  wait "$relay" 2>/dev/null || true
  cat "$ROOM_DIR/server.log"
  rm -rf "$ROOM_DIR"
}
trap cleanup EXIT
for attempt in {1..100}; do
  kill -0 "$relay"
  if grep -q "listening on port $LAN_PORT" "$ROOM_DIR/server.log" &&
     curl --noproxy '*' -fsS -o /dev/null "http://$BIND:$PORT/healthz" &&
     curl --noproxy '*' -fsS -o /dev/null "http://$BIND:$LAN_PORT/healthz"; then break; fi
  if (( attempt == 100 )); then exit 1; fi
  sleep 0.1
done
export GAME_URL="http://$BIND:$PORT"
if [[ "$suite" != browser ]]; then android/test/mixed.sh "$GAME_URL"; fi
if [[ "$suite" != game ]]; then
  node web/recovery.test.mjs
  node web/test.mjs
  CHANNEL="" WEBKIT=1 node web/test.mjs
  LAN=1 GAME_URL="http://$BIND:$LAN_PORT" node web/test.mjs
fi

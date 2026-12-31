#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p build
work=$(mktemp -d "$PWD/build/test.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/gen"
source android/dependencies.sh
javac -Werror -Xlint:all,-options -proc:none -cp "$ws:$proto" -d "$work" core/*.java desktop/Shot.java \
    android/com/steeloutpost/core/*.java "$work/gen/outpost/Relay.java" android/test/MixedGame.java
java -ea -Djava.awt.headless=true -cp "$work:$ws:$proto" MixedGame "${1:-http://127.0.0.1:8080}"

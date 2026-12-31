#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
javac --release 17 -encoding UTF-8 -Xlint:all -Werror -d "$classes" core/*.java desktop/*.java tests/java/*.java
run_test() { java -ea -Djava.awt.headless=true -cp "$classes" "$1"; }
case "$1" in
  lint) ;;
  unit) run_test com.steeloutpost.core.CoreTest ;;
  integration)
    run_test com.steeloutpost.core.CheckpointTest
    run_test DirectRecovery
    run_test Sim
    ;;
  *) exit 2 ;;
esac

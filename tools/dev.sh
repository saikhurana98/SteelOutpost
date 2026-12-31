#!/usr/bin/env bash
# Use the local Homebrew toolchains when the shell has no JDK or Maven.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $(uname -s) == Darwin ]]; then
  export PATH="/opt/homebrew/opt/node@24/bin:/opt/homebrew/bin:$PATH"
  if [[ -z "${JAVA_HOME:-}" && -d /opt/homebrew/opt/openjdk@21 ]]; then
    export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
  fi
  if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
  if ! command -v mvn >/dev/null; then
    export PATH="$HOME/Library/Application Support/SteelOutpostBuilder/maven/bin:$PATH"
  fi
  if [[ -z "${ANDROID_HOME:-}" && -d "$PWD/build/sdk/platforms" ]]; then
    export ANDROID_HOME="$PWD/build/sdk"
  fi
fi
exec "$@"

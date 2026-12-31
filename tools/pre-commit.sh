#!/usr/bin/env bash
set -euo pipefail
git diff --cached --check
if git diff --cached --name-only --diff-filter=ACMR | grep -Ei '(^|/)(\.env($|\.)|[^/]*\.(jks|keystore|p12|pem|mobileprovision|key))$'; then
  echo "Keep credentials out of version control" >&2
  exit 1
fi
tools/dev.sh npm run check

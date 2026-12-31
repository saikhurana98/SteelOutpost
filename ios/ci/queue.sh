#!/bin/bash
# Installed as post-commit and post-merge. Never fetch or run remote refs.
set -euo pipefail
umask 077
[[ "$(git symbolic-ref --short -q HEAD || true)" == main ]] || exit 0
base="$HOME/Library/Application Support/SteelOutpostBuilder"
rev=$(git rev-parse HEAD)
files=(ios/ci/build.sh ios/App ios/project.yml ios/SteelOutpost.xcodeproj core web/java web/static res assets pom.xml package.json package-lock.json)
before=HEAD^
if [[ "${0##*/}" == post-merge ]]; then before=ORIG_HEAD; fi
if [[ "${1:-}" != --force ]] && git diff --quiet "$before" HEAD -- "${files[@]}"; then exit 0; fi
git archive --format=tar "$rev" -- "${files[@]}" > "$base/queue/$rev.tar.tmp"
mv "$base/queue/$rev.tar.tmp" "$base/queue/$rev.tar"
echo "$rev" > "$base/request.tmp"
mv "$base/request.tmp" "$base/request"
launchctl kickstart "gui/$(id -u)/in.makesomething.steeloutpost.builder"

#!/usr/bin/env bash
# Read-only release gate. Download unsigned outputs to a fresh, revision-specific directory.
set -euo pipefail
cd "$(dirname "$0")/.."
repo=saikhurana98/SteelOutpost
rev=$(git rev-parse HEAD)
[[ -z "$(git status --porcelain)" ]] || { echo "Use a clean checkout" >&2; exit 1; }
[[ "$(gh api "repos/$repo/commits/main" --jq .sha)" == "$rev" ]] || {
  echo "Check out the current main revision" >&2; exit 1;
}
run=$(gh run list --repo "$repo" --workflow build.yml --branch main --event push --commit "$rev" \
  --limit 1 --json databaseId,conclusion --jq '.[0] | select(.conclusion == "success") | .databaseId')
[[ "$run" =~ ^[0-9]+$ ]] || { echo "No successful main build for $rev" >&2; exit 1; }
ct=${STEEL_CHECK_CT:?Set STEEL_CHECK_CT to the home test container number}
[[ "$ct" =~ ^[0-9]+$ ]] || exit 2
verified=$(ssh -o BatchMode=yes -o ConnectTimeout=10 pve-home "pct exec $ct -- cat /var/lib/steel-checks/passed")
[[ "$verified" == "$rev" ]] || { echo "Waiting for home verification of $rev" >&2; exit 1; }
mkdir -p build
work=$(mktemp -d "$PWD/build/stage.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
gh run download "$run" --repo "$repo" --name web --dir "$work/web"
gh run download "$run" --repo "$repo" --name Android-unsigned --dir "$work"
unzip -tq "$work/SteelOutpost-unsigned.apk"
for file in classes.wasm index.html relay.proto protobuf.min.js; do test -s "$work/web/$file"; done
if [[ "${1:-}" == --apple ]]; then
  out="$HOME/Library/Application Support/SteelOutpostBuilder/out"
  for name in "$rev.zip" "$rev-iphoneos-unsigned.zip"; do
    unzip -tq "$out/$name"
    cp "$out/$name" "$work"
  done
elif [[ $# -ne 0 ]]; then exit 2; fi
printf '%s\n' "$rev" > "$work/REVISION"
destination="build/candidate-$rev-$run"
[[ ! -e "$destination" ]] || { echo "$destination already exists" >&2; exit 1; }
mv "$work" "$destination"
echo "Staged $destination for review. Signing and publication remain manual."

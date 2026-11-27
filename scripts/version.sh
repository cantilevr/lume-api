#!/usr/bin/env bash
# The next lume-api version (doc-6, Versions).
# Usage: version.sh <spec> [<latest tag> <latest spec>]
# Prints "version=<x.y.z>", "bump=<first|major|minor|patch>" and "reason=<text>".
set -euo pipefail

spec=${1:?spec}
latest=${2:-}
base=${3:-}

if [[ -z $latest ]]; then
  printf 'version=0.1.0\nbump=first\nreason=no earlier release\n'
  exit 0
fi

[[ $latest =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || { echo "not a version tag: $latest" >&2; exit 1; }
major=${BASH_REMATCH[1]} minor=${BASH_REMATCH[2]} patch=${BASH_REMATCH[3]}

changelog=$(oasdiff changelog "$base" "$spec" --format json)
breaking=$(jq '[.[] | select(.level == 3)] | length' <<<"$changelog")
changes=$(jq 'length' <<<"$changelog")
if (( breaking > 0 )); then
  printf 'version=%d.0.0\nbump=major\nreason=%d breaking change(s)\n' $((major + 1)) "$breaking"
elif (( changes > 0 )); then
  printf 'version=%d.%d.0\nbump=minor\nreason=%d change(s) to the contract\n' "$major" $((minor + 1)) "$changes"
else
  printf 'version=%d.%d.%d\nbump=patch\nreason=no change to the contract\n' "$major" "$minor" $((patch + 1))
fi

#!/usr/bin/env bash
# The next lume-api version (doc-6, Versions).
# Usage: version.sh <latest tag> <latest specs dir> <spec>...
# An empty tag means no earlier release. Each spec is compared with the file of the same name in the
# latest specs dir; one missing there counts as a change. The larger bump wins.
# Prints "version=<x.y.z>", "bump=<first|major|minor|patch>", "reason=<text>" and
# "changed=<the specs that changed, by file name>".
set -euo pipefail

(( $# >= 3 )) || { echo "usage: version.sh <latest tag> <latest specs dir> <spec>..." >&2; exit 1; }
latest=$1
base_dir=$2
shift 2

if [[ -z $latest ]]; then
  printf 'version=0.1.0\nbump=first\nreason=no earlier release\n'
  printf 'changed=%s\n' "$(for spec in "$@"; do basename "$spec"; done | paste -sd ' ' -)"
  exit 0
fi

[[ $latest =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || { echo "not a version tag: $latest" >&2; exit 1; }
major=${BASH_REMATCH[1]} minor=${BASH_REMATCH[2]} patch=${BASH_REMATCH[3]}

breaking=0
changes=0
changed=()
for spec in "$@"; do
  base="$base_dir/$(basename "$spec")"
  if [[ ! -f $base ]]; then
    changes=$((changes + 1))
    changed+=("$(basename "$spec")")
    continue
  fi
  changelog=$(oasdiff changelog "$base" "$spec" --format json)
  count=$(jq 'length' <<<"$changelog")
  breaking=$((breaking + $(jq '[.[] | select(.level == 3)] | length' <<<"$changelog")))
  changes=$((changes + count))
  if (( count > 0 )); then
    changed+=("$(basename "$spec")")
  fi
done

if (( breaking > 0 )); then
  printf 'version=%d.0.0\nbump=major\nreason=%d breaking change(s)\n' $((major + 1)) "$breaking"
elif (( changes > 0 )); then
  printf 'version=%d.%d.0\nbump=minor\nreason=%d change(s) to the contract\n' "$major" $((minor + 1)) "$changes"
else
  printf 'version=%d.%d.%d\nbump=patch\nreason=no change to the contract\n' "$major" "$minor" $((patch + 1))
fi
printf 'changed=%s\n' "${changed[*]-}"

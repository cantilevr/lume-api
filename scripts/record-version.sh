#!/usr/bin/env bash
# Commits a lume-api version to lume-infra's integration branch of the same name, creating that branch
# from main if lume-infra has none (doc-6, Until staging exists).
# Usage: record-version.sh <lume-infra checkout> <branch> <version> <pull request title>
# Run in a checkout whose git identity is lume-bot and whose origin it can push to.
set -euo pipefail

infra=${1:?lume-infra checkout}
branch=${2:?branch}
version=${3:?version}
title=${4:?pull request title}

values=environments/production/lume-api/values.yaml
task=$(grep -oE '^LUME-[0-9]+' <<< "$title") || { echo "no task in the title: $title" >&2; exit 1; }
subject="$task: record lume-api $version"

cd "$infra"
for attempt in 1 2 3 4 5; do
  if git ls-remote --exit-code --heads origin "$branch" > /dev/null; then
    git fetch --quiet origin "$branch"
    git checkout --quiet -B "$branch" "origin/$branch"
  else
    git fetch --quiet origin main
    git checkout --quiet -B "$branch" origin/main
  fi
  [[ -f $values ]] || { echo "$branch has no $values" >&2; exit 1; }
  sed -i -E "/^image:/,/^[^ ]/ s/^(  tag: ).*/\1$version/" "$values"
  [[ $(yq '.image.tag' "$values") == "$version" ]] || { echo "$values has no image.tag to set" >&2; exit 1; }
  if git diff --quiet; then
    echo "$branch already records lume-api $version"
    exit 0
  fi
  git commit --quiet --no-verify -m "$subject" -- "$values"
  if git push --quiet origin "HEAD:refs/heads/$branch"; then
    echo "$subject, on $branch"
    exit 0
  fi
  sleep $((attempt * 5))
done
echo "couldn't push lume-api $version to lume-infra's $branch" >&2
exit 1

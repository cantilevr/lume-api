#!/usr/bin/env bash
# The clients a release publishes (doc-6, Versions).
# Usage: clients.sh <owner> <next version>
# Each client is compared with its own latest version on GitHub Packages: published when it has none,
# when its spec changed since that version's release (as oasdiff sees it, or in the permissions held
# outside any account, which oasdiff doesn't read), or when its code changed since that version's
# tag; skipped when the next version is already published. Run from the repo's root, with the tags
# fetched, oasdiff installed, gh signed in, and PACKAGES_TOKEN set to a token that reads the org's
# packages.
# Prints "clients=<the client directories to publish>".
set -euo pipefail

(( $# == 2 )) || { echo "usage: clients.sh <owner> <next version>" >&2; exit 1; }
owner=$1
next=$2
: "${PACKAGES_TOKEN:?PACKAGES_TOKEN must be set}"

spec_of() {
  case $1 in
    api-client) echo openapi.json ;;
    admin-client) echo openapi-admin.json ;;
  esac
}
shared=(
  clients/mutator/src clients/mutator/package.json
  clients/scripts clients/orval.config.ts clients/tsdown.config.ts
  clients/package.json clients/pnpm-lock.yaml clients/pnpm-workspace.yaml clients/tsconfig.json
)

versions_of() {
  local name errors versions
  name=$(jq -r .name "clients/$1/package.json")
  errors=$(mktemp)
  if versions=$(GH_TOKEN=$PACKAGES_TOKEN gh api --paginate "orgs/$owner/packages/npm/${name#*/}/versions" -q '.[].name' 2>"$errors"); then
    echo "$versions"
    return 0
  fi
  if grep -q "HTTP 404" "$errors"; then
    return 0
  fi
  cat "$errors" >&2
  return 1
}

spec_changed() {
  local spec=$1 version=$2 base changes
  base=$(mktemp -d)
  gh release download "v$version" --pattern "$spec" --dir "$base" \
    || { echo "no $spec on release v$version" >&2; exit 1; }
  changes=$(oasdiff changelog "$base/$spec" "$spec" --format json | jq length) || exit 1
  (( changes > 0 )) || [[ $(held_outside_accounts "$base/$spec") != $(held_outside_accounts "$spec") ]]
}

held_outside_accounts() {
  jq -c '.components.schemas.Permission["x-held-outside-accounts"]' "$1"
}

code_changed() {
  local client=$1 version=$2
  git rev-parse --verify --quiet "v$version^{commit}" > /dev/null \
    || { echo "no tag v$version for $client's latest version" >&2; exit 1; }
  ! git diff --quiet "v$version" HEAD -- "clients/$client/src" "clients/$client/package.json" "${shared[@]}"
}

publish=()
for client in api-client admin-client; do
  versions=$(versions_of "$client")
  if [[ -z $versions ]]; then
    publish+=("$client")
  elif grep -qxF "$next" <<<"$versions"; then
    continue
  else
    latest=$(sort -V <<<"$versions" | tail -n 1)
    if spec_changed "$(spec_of "$client")" "$latest" || code_changed "$client" "$latest"; then
      publish+=("$client")
    fi
  fi
done

printf 'clients=%s\n' "${publish[*]-}"

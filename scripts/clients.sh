#!/usr/bin/env bash
# The clients a release publishes (doc-6, Versions).
# Usage: clients.sh <latest tag> <changed specs> <published clients>
# A client is published when it never was, when its spec changed, or when its code changed since the
# latest tag. Run from the repo's root, with the latest tag fetched.
# Prints "clients=<the client directories to publish>".
set -euo pipefail

(( $# == 3 )) || { echo "usage: clients.sh <latest tag> <changed specs> <published clients>" >&2; exit 1; }
latest=$1
changed=" $2 "
published=" $3 "

spec_of() {
  case $1 in
    api-client) echo openapi.json ;;
    admin-client) echo openapi-admin.json ;;
  esac
}
shared=(
  clients/mutator/src clients/mutator/package.json
  clients/scripts clients/orval.config.ts clients/tsdown.config.ts
  clients/package.json clients/pnpm-lock.yaml
)

publish=()
for client in api-client admin-client; do
  if [[ $published != *" $client "* || $changed == *" $(spec_of "$client") "* || -z $latest ]]; then
    publish+=("$client")
  elif ! git diff --quiet "$latest" HEAD -- "clients/$client/src" "clients/$client/package.json" "${shared[@]}"; then
    publish+=("$client")
  fi
done

printf 'clients=%s\n' "${publish[*]-}"

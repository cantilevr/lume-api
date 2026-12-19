#!/usr/bin/env bash
# Starts a built lume-api image against a fresh Postgres and waits for it to be ready.
# Usage: check-image.sh <image> <architecture>
# Fails if the image isn't for that architecture, or isn't ready within 5 minutes; then prints both
# containers' logs. The settings are placeholders: nothing reaches mail or files at startup.
set -euo pipefail

(( $# == 2 )) || { echo "usage: check-image.sh <image> <architecture>" >&2; exit 1; }
image=$1
architecture=$2
roles="$(cd "$(dirname "$0")/.." && pwd)/src/test/resources/database/roles.sql"

actual=$(docker image inspect "$image" --format '{{.Architecture}}')
[[ $actual == "$architecture" ]] || { echo "$image is $actual, not $architecture" >&2; exit 1; }

cleanup() {
  docker rm -f lume-check-api lume-check-postgres > /dev/null 2>&1 || true
  docker network rm lume-check > /dev/null 2>&1 || true
}
trap cleanup EXIT

docker network create lume-check > /dev/null
docker run -d --name lume-check-postgres --network lume-check \
  -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=lume \
  -v "$roles:/docker-entrypoint-initdb.d/roles.sql:ro" \
  postgres:18-alpine > /dev/null
docker run -d --name lume-check-api --network lume-check --platform "linux/$architecture" -p 8081:8081 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://lume-check-postgres:5432/lume \
  -e SPRING_DATASOURCE_USERNAME=lume_app -e SPRING_DATASOURCE_PASSWORD=lume_app \
  -e SPRING_FLYWAY_USER=lume_owner -e SPRING_FLYWAY_PASSWORD=lume_owner \
  -e LUME_ADMIN_APIKEYHASH=0000000000000000000000000000000000000000000000000000000000000000 \
  -e LUME_EMAIL_SENDER=smtp -e "LUME_EMAIL_FROM=lume <no-reply@lume.test>" \
  -e SPRING_MAIL_HOST=localhost -e SPRING_MAIL_PORT=1025 \
  -e LUME_WEB_SIGNINURL=http://localhost/sign-in -e LUME_WEB_ALLOWEDORIGIN=http://localhost \
  -e LUME_OAUTH_ISSUER=http://localhost:8080 -e LUME_OAUTH_CONNECTURL=http://localhost/connect \
  -e LUME_FILES_BUCKET=lume-files -e LUME_FILES_ENDPOINT=http://localhost:9000 \
  -e LUME_FILES_ACCESSKEYID=check -e LUME_FILES_SECRETACCESSKEY=check \
  -e LUME_FILES_PUBLICBASEURL=http://localhost:9000/lume-files \
  "$image" > /dev/null

for _ in $(seq 150); do
  if curl -sf http://localhost:8081/actuator/health/readiness | grep -q '"UP"'; then
    echo "$image ($architecture) is ready"
    exit 0
  fi
  sleep 2
done

echo "$image ($architecture) wasn't ready within 5 minutes" >&2
docker logs lume-check-postgres
docker logs lume-check-api
exit 1

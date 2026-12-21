#!/usr/bin/env bash
# Runs the Flyway migrations of this checkout on the scratch copy of production that
# restore-check.sh made, before they run on production at the start of the deployed app: they must
# run, keep every row, and leave the schema of src/test/resources/schema/schema.txt (a table that
# someone changed in production by hand fails here). The test is MigrationOnProductionCopyTest;
# it refuses a database that is not on this machine, and the copy is reached through `flyctl proxy`.
# The token of the organization is not passed to Gradle: the build runs code of dependencies.
# Usage: migrate-check.sh <scratch app> <database>. Needs: FLY_API_TOKEN, FLY_ORG.
# For the tests: GRADLEW (the Gradle wrapper), PROXY_PORT, PROXY_TRIES (0 = do not wait for the port).
set -euo pipefail
source "$(dirname "$0")/lib.sh"
scratch=${1:?scratch app}
db=${2:?database}
port=${PROXY_PORT:-15432}
root=$(cd "$(dirname "$0")/.." && pwd)

password=$(flyctl ssh console --app "$scratch" --command "sh -c 'echo \$OPERATOR_PASSWORD'" | tr -d '\r' | tail -1)
[ -n "$password" ] || { echo "no password of the scratch database" >&2; exit 1; }
[ -z "${GITHUB_ACTIONS:-}" ] || echo "::add-mask::$password"

flyctl proxy "$port:5432" --app "$scratch" > /dev/null 2>&1 &
proxy=$!
trap 'kill "$proxy" 2> /dev/null || true' EXIT
for ((i = 0; i < ${PROXY_TRIES:-30}; i++)); do
  (: < "/dev/tcp/127.0.0.1/$port") 2> /dev/null && break
  sleep 1
done
if [ "${PROXY_TRIES:-30}" -gt 0 ] && ! (: < "/dev/tcp/127.0.0.1/$port") 2> /dev/null; then
  echo "the proxy to $scratch does not answer on port $port" >&2
  exit 1
fi

cd "$root"
# cleanTest and no build cache: the environment is not an input of the test task, so a cached
# result of an earlier run would stand in for this one. -x processResources: the migrations are
# read from the folders, the build of the frontend is not needed.
env -u FLY_API_TOKEN -u FLY_ORG -u GH_TOKEN \
  MIGRATION_COPY_URL="jdbc:postgresql://127.0.0.1:$port/$db" MIGRATION_COPY_USER=postgres \
  MIGRATION_COPY_PASSWORD="$password" \
  MIGRATION_COPY_LOCATIONS='filesystem:src/main/resources/de/fourteen/*/migration' \
  "${GRADLEW:-./gradlew}" cleanTest test --no-build-cache -x processResources \
  --tests '*MigrationOnProductionCopyTest'
echo "migrations on the copy of production: ok"

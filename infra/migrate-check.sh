#!/usr/bin/env bash
# Runs the Flyway migrations of this checkout on a copy of production before they run on production
# at the start of the deployed app: they must run, keep every row, and leave the schema of
# src/test/resources/schema/schema.txt (a table that someone changed in production by hand fails
# here). The copy is the dump that restore-check.sh wrote (DUMP=<file>), loaded into a Postgres in
# Docker on this machine; the test is MigrationOnProductionCopyTest.
# Needs no token, and gets none: the build runs code of dependencies. Run it in a step that has no
# token of Fly in its environment, after the step of restore-check.sh.
# Usage: migrate-check.sh <dump> <database>. Needs: Docker.
# For the tests: GRADLEW (the Gradle wrapper), COPY_PORT, READY_TRIES (0 = do not wait for Postgres).
set -euo pipefail
source "$(dirname "$0")/lib.sh"
dump=${1:?dump}
db=${2:?database}
port=${COPY_PORT:-15433}
root=$(cd "$(dirname "$0")/.." && pwd)
[ -s "$dump" ] || { echo "no dump at $dump" >&2; exit 1; }

container=migrate-check-$$
password=$(od -An -tx1 -N16 /dev/urandom | tr -d ' \n')
docker run -d --rm --name "$container" -p "127.0.0.1:$port:5432" -e POSTGRES_PASSWORD="$password" \
  "$(postgres_image)" > /dev/null
trap 'docker rm -f "$container" > /dev/null 2>&1 || true' EXIT
# Over TCP: during its first start the image runs a server on the socket only.
for ((i = 0; i < ${READY_TRIES:-60}; i++)); do
  docker exec "$container" pg_isready --host 127.0.0.1 --username postgres > /dev/null 2>&1 && break
  sleep 1
done
docker exec "$container" createdb --username postgres "$db"
docker exec -i "$container" pg_restore --username postgres --no-owner --no-privileges --exit-on-error \
  --dbname "$db" < "$dump"

cd "$root"
# cleanTest and no build cache: the environment is not an input of the test task, so a cached
# result of an earlier run would stand in for this one. No daemon: no process of the build outlives
# the step. -x processResources: the migrations are read from the folders, the build of the
# frontend is not needed.
env -u FLY_API_TOKEN -u FLY_ORG -u GH_TOKEN \
  MIGRATION_COPY_URL="jdbc:postgresql://127.0.0.1:$port/$db" MIGRATION_COPY_USER=postgres \
  MIGRATION_COPY_PASSWORD="$password" \
  MIGRATION_COPY_LOCATIONS='filesystem:src/main/resources/de/fourteen/notes/*/migration' \
  "${GRADLEW:-./gradlew}" cleanTest test --no-daemon --no-build-cache -x processResources \
  --tests '*MigrationOnProductionCopyTest'
echo "migrations on the copy of production: ok"

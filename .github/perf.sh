#!/usr/bin/env bash
# Performance test: runs perf/notes.js (k6) against the production image (compose.yaml: the jar plus
# a Postgres with 512 MB, like on Fly), logged in with the dev login of compose.yaml. After the run
# the outbox of the domain events must be empty: a backlog means the delivery does not keep up.
# The thresholds of the scenarios are in perf/notes.js; a miss fails the run. Needs Docker and the
# jar (./gradlew bootJar). Reports: build/perf/<scenario>/.
#   perf.sh [smoke|load|volume]   the scenario (default: smoke)
set -euo pipefail
cd "$(dirname "$0")/.."

profile=${1:-smoke}
k6=grafana/k6:1.4.2
project=perf
out=build/perf/$profile
[ -f build/libs/notes.jar ] || { echo "perf: build/libs/notes.jar is missing (./gradlew bootJar)" >&2; exit 1; }

rm -rf "$out"
mkdir -p "$out"
# The test reaches the application through the Docker network, so the published port 8080 is not
# needed (and may be taken on a workstation).
printf 'services:\n  app:\n    ports: !reset []\n' > "$out/compose.override.yaml"
compose=(docker compose -p "$project" -f compose.yaml -f "$out/compose.override.yaml")
cleanup() {
  "${compose[@]}" logs app > "$out/app.log" 2>&1 || true
  "${compose[@]}" down -v > /dev/null 2>&1 || true
}
trap cleanup EXIT
"${compose[@]}" up -d --build

network="${project}_default"
echo "perf: waiting for the application"
for _ in $(seq 60); do
  docker run --rm --network "$network" --entrypoint wget "$k6" -q -O /dev/null http://app:8080/actuator/health 2> /dev/null && break
  sleep 2
done
docker run --rm --network "$network" --entrypoint wget "$k6" -q -O /dev/null http://app:8080/actuator/health

status=0
docker run --rm --network "$network" --user "$(id -u):$(id -g)" \
  -v "$PWD/perf:/perf:ro" -v "$PWD/$out:/out:rw" \
  -e PROFILE="$profile" -e BASE_URL=http://app:8080 \
  "$k6" run --summary-export /out/summary.json /perf/notes.js || status=$?
echo "perf: k6 exit status $status (99: a threshold failed)"

# The outbox: the delivery may lag behind the writes, but must catch up (completed entries are deleted).
backlog=-1
for _ in $(seq 30); do
  backlog=$("${compose[@]}" exec -T db psql -U postgres -tA -c 'select count(*) from event_publication' | tr -d '[:space:]')
  [ "$backlog" = 0 ] && break
  sleep 1
done
echo "perf: outbox backlog after the run: $backlog"
[ "$backlog" = 0 ] || status=1
exit "$status"

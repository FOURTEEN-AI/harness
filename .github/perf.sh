#!/usr/bin/env bash
# Performance test: runs perf/notes.js (k6) against the production image (compose.yaml: the jar plus
# a Postgres, each with its memory on Fly), logged in with the dev login of compose.yaml. After the run
# the outbox of the domain events must be empty: a backlog means the delivery does not keep up.
# The volume test seeds its notes in a k6 run of its own and reads once the outbox is empty.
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

run_k6() { # <profile> [option of k6 run]...
  local name=$1
  shift
  docker run --rm --network "$network" --user "$(id -u):$(id -g)" \
    -v "$PWD/perf:/perf:ro" -v "$PWD/$out:/out:rw" \
    -e PROFILE="$name" -e BASE_URL=http://app:8080 \
    "$k6" run "$@" /perf/notes.js
}

# The outbox: the delivery may lag behind the writes, but must catch up (completed entries are deleted).
wait_for_outbox() { # <when> <limit in seconds>
  local start=$SECONDS first='' backlog
  while :; do
    backlog=$("${compose[@]}" exec -T db psql -U postgres -tA -c 'select count(*) from event_publication' | tr -d '[:space:]')
    first=${first:-$backlog}
    if [ "$backlog" = 0 ] || [ $((SECONDS - start)) -ge "$2" ]; then break; fi
    sleep 1
  done
  echo "perf: outbox backlog $1: ${first:-unknown}, after $((SECONDS - start)) s: ${backlog:-unknown}"
  [ "$backlog" = 0 ]
}

# The read is measured without the delivery of the seeded notes, which shares the 3 connections of the pool.
if [ "$profile" = volume ]; then
  run_k6 seed || { echo "perf: the seed failed" >&2; exit 1; }
  wait_for_outbox "before the read" 120 || { echo "perf: the outbox did not catch up with the seed" >&2; exit 1; }
fi

status=0
run_k6 "$profile" --summary-export /out/summary.json || status=$?
echo "perf: k6 exit status $status (99: a threshold failed)"
wait_for_outbox "after the run" 30 || status=1
exit "$status"

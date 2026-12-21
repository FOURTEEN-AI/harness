#!/usr/bin/env bash
# Restores the latest snapshot of the database volume into a scratch Postgres, counts the notes and
# removes it again. Fails if the restore does not work or the table is empty (SKIP_NOTE_COUNT=1: an
# empty database is no reason to stop a deploy). With DUMP=<file> it also writes a dump of the copy
# (pg_dump, custom format) for infra/migrate-check.sh, which runs the migrations on it in a later
# step that has no token of Fly.
# flyctl runs with a home of its own that is removed at the end, after its agent is stopped: the
# agent holds the org token, and ~/.fly the WireGuard keys of the org, so a later step finds neither.
# Needs: FLY_API_TOKEN (org token), FLY_ORG, Docker for DUMP. Parameters: APP.
set -euo pipefail
source "$(dirname "$0")/lib.sh"
: "${FLY_ORG:?}"
APP=${APP:-harness-fourteen-it}
DB_APP=$APP-db
SCRATCH=$APP-restore
REGION=${REGION:-fra}
port=${PROXY_PORT:-15432}
FLY_HOME=$(mktemp -d)
export FLY_HOME
proxy=
cleanup() {
  [ -z "$proxy" ] || kill "$proxy" 2> /dev/null || true
  if app_exists "$SCRATCH"; then flyctl apps destroy "$SCRATCH" --yes; fi
  flyctl agent stop > /dev/null 2>&1 || true
  rm -rf "$FLY_HOME"
}
trap cleanup EXIT
if app_exists "$SCRATCH"; then flyctl apps destroy "$SCRATCH" --yes; fi

volume=$(flyctl volumes list --app "$DB_APP" --json | jq -r 'first | .id')
snapshot=$(flyctl volumes snapshots list "$volume" --app "$DB_APP" --json | jq -r '[.[] | select(.status == "created")] | sort_by(.created_at) | last | .id // empty')
[ -n "$snapshot" ] || { echo "no snapshot of $volume" >&2; exit 1; }

flyctl postgres create --name "$SCRATCH" --org "$FLY_ORG" --region "$REGION" --initial-cluster-size 1 \
  --vm-size shared-cpu-1x --volume-size 1 --snapshot-id "$snapshot" > /dev/null
db=${APP//-/_}
count=$(flyctl ssh console --app "$SCRATCH" --command \
  "sh -c 'psql postgres://postgres:\$OPERATOR_PASSWORD@localhost:5432/$db -Atc \"select count(*) from note\"'" \
  | tr -d '\r' | tail -1)
echo "restored $snapshot: $count notes"
[ -n "${SKIP_NOTE_COUNT:-}" ] || { [[ "$count" =~ ^[0-9]+$ ]] && [ "$count" -gt 0 ]; }
[ -n "${DUMP:-}" ] || exit 0

PGPASSWORD=$(flyctl ssh console --app "$SCRATCH" --command "sh -c 'echo \$OPERATOR_PASSWORD'" | tr -d '\r' | tail -1)
[ -n "$PGPASSWORD" ] || { echo "no password of the scratch database" >&2; exit 1; }
[ -z "${GITHUB_ACTIONS:-}" ] || echo "::add-mask::$PGPASSWORD"
export PGPASSWORD
# Not through the function of lib.sh: $! must be flyctl itself, not a subshell.
HOME=$FLY_HOME command flyctl proxy "$port:5432" --app "$SCRATCH" > /dev/null 2>&1 &
proxy=$!
for ((i = 0; i < ${PROXY_TRIES:-30}; i++)); do
  (: < "/dev/tcp/127.0.0.1/$port") 2> /dev/null && break
  sleep 1
done
if [ "${PROXY_TRIES:-30}" -gt 0 ] && ! (: < "/dev/tcp/127.0.0.1/$port") 2> /dev/null; then
  echo "the proxy to $SCRATCH does not answer on port $port" >&2
  exit 1
fi
# pg_dump of the image the tests use (17), not of the runner: it must not be older than the server.
docker run --rm --network host -e PGPASSWORD postgres:17-alpine \
  pg_dump --host 127.0.0.1 --port "$port" --username postgres --format custom --dbname "$db" > "$DUMP"
echo "dumped the copy to $DUMP"

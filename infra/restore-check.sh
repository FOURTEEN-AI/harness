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
# The workflows give each run a name of its own (migrate-copy.yml), so two runs never share one.
SCRATCH=${SCRATCH:-$APP-restore}
REGION=${REGION:-fra}
port=${PROXY_PORT:-15432}
FLY_HOME=$(mktemp -d)
export FLY_HOME
proxy=
# Every part runs, whatever fails before it: a failed removal of the scratch must not leave the
# agent with the org token running. A scratch that could not be removed fails the script.
cleanup() {
  local status=$? left=
  set +e
  [ -z "$proxy" ] || kill "$proxy" 2> /dev/null
  ( if app_exists "$SCRATCH"; then flyctl apps destroy "$SCRATCH" --yes; fi ) || left=1
  flyctl agent stop > /dev/null 2>&1
  rm -rf "$FLY_HOME"
  [ -z "$left" ] || { echo "could not remove the scratch database $SCRATCH" >&2; status=1; }
  trap - EXIT
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT TERM
if app_exists "$SCRATCH"; then flyctl apps destroy "$SCRATCH" --yes; fi

# The cluster in use, and its major version: a snapshot runs only on the version that wrote it, which
# is not the one of infra/postgres/production while an upgrade waits (postgres-upgrade.sh).
DB_APP=$(active_db_app "$APP") || { echo "no single Postgres cluster of $APP is in use" >&2; exit 1; }
major=$(db_major "$DB_APP")
[ -n "$major" ] || { echo "could not read the PostgreSQL version of $DB_APP" >&2; exit 1; }
volume=$(flyctl volumes list --app "$DB_APP" --json | jq -r 'first | .id')
snapshot=$(flyctl volumes snapshots list "$volume" --app "$DB_APP" --json | jq -r '[.[] | select(.status == "created")] | sort_by(.created_at) | last | .id // empty')
[ -n "$snapshot" ] || { echo "no snapshot of $volume" >&2; exit 1; }

flyctl postgres create --name "$SCRATCH" --org "$FLY_ORG" --region "$REGION" --initial-cluster-size 1 \
  --image-ref "flyio/postgres-flex:$major" --vm-size shared-cpu-1x --volume-size 1 --snapshot-id "$snapshot" > /dev/null
db=${APP//-/_}
count=$(flyctl ssh console --app "$SCRATCH" --command \
  "sh -c 'psql postgres://postgres:\$OPERATOR_PASSWORD@localhost:5432/$db -Atc \"select count(*) from note\"'" \
  | tr -d '\r' | tail -1)
echo "restored $snapshot: $count notes"
if [ -z "${SKIP_NOTE_COUNT:-}" ] && ! { [[ "$count" =~ ^[0-9]+$ ]] && [ "$count" -gt 0 ]; }; then
  echo "the copy has no notes (count: '$count')" >&2
  exit 1
fi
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
# pg_dump of the image the tests use (infra/postgres/Dockerfile), not of the runner: it must not be older than the server.
docker run --rm --network host -e PGPASSWORD "$(postgres_image)" \
  pg_dump --host 127.0.0.1 --port "$port" --username postgres --format custom --dbname "$db" > "$DUMP"
echo "dumped the copy to $DUMP"

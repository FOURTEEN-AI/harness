#!/usr/bin/env bash
# Upgrades the Postgres of production to the major version of infra/postgres/production. A new major
# version cannot run on the data of the old one, so this is a move to a new cluster:
#   1. the image flyio/postgres-flex:<major> must exist, else nothing happens (exit 3, reported)
#   2. a new cluster <app>-db-<major> next to the one in use (SOURCE)
#   3. SOURCE becomes read-only: the app keeps reading, a write fails until the switch
#   4. pg_dump of SOURCE into pg_restore on the new cluster, with the tools of infra/postgres/Dockerfile
#      (the new major version); the tables belong to the user of the app, as after `postgres attach`
#   5. every table must have as many rows on the new cluster as on SOURCE
#   6. DATABASE_URL of the app names the new cluster, and the app must answer /actuator/health
#   7. a first snapshot of the new cluster; SOURCE is stopped and kept: reconcile.sh removes it after
#      30 days
# A failure before step 6 removes the new cluster and makes SOURCE writable again; the next run tries
# again. A failure of step 6 switches DATABASE_URL back to SOURCE (with a new password of its user)
# and stops the new cluster; it stays as a hint, and the next runs report it instead of trying again
# until a human removes it.
# A run killed between steps 3 and 7 leaves both clusters started and SOURCE read-only; reconcile.sh
# reports that and changes nothing: look up which cluster DATABASE_URL names, then stop the other one
# (and run `ALTER DATABASE <db> RESET default_transaction_read_only` on SOURCE if it stays in use).
# Needs: FLY_API_TOKEN (org token), FLY_ORG, SOURCE, Docker. Parameters: APP, REGION, REPORT.
# For the tests: PROXY_TRIES (0 = do not wait for the proxies), HEALTH_TRIES, HEALTH_DELAY.
# Exit 0: upgraded. 1: failed (reported). 3: not possible yet (reported).
set -euo pipefail
source "$(dirname "$0")/lib.sh"
: "${FLY_ORG:?}" "${SOURCE:?}"
APP=${APP:-harness-fourteen-it}
REGION=${REGION:-fra}
REPORT=${REPORT:-/dev/null}
changed() { echo "$*"; echo "- $*" >> "$REPORT"; }
major=$(postgres_production_major)
TARGET=$APP-db-$major
db=${APP//-/_}
user=$db  # the user and the database that `flyctl postgres attach` makes for the app
source_port=${SOURCE_PORT:-15434}
target_port=${TARGET_PORT:-15435}

if ! docker manifest inspect "flyio/postgres-flex:$major" > /dev/null 2>&1; then
  changed "flyio/postgres-flex:$major does not exist yet: $SOURCE stays on its version"
  exit 3
fi
if app_exists "$TARGET"; then
  changed "$TARGET is left from an upgrade that failed after the switch: see the earlier report, remove it, and the next run tries again"
  exit 1
fi

FLY_HOME=$(mktemp -d)
export FLY_HOME
proxies=() created='' readonly='' switched='' reported=''
# A failure before the switch undoes everything; the agent of flyctl holds the org token and goes in
# any case (see restore-check.sh).
cleanup() {
  local status=$?
  set +e
  if [ "$status" -ne 0 ] && [ -z "$switched" ]; then
    [ -z "$readonly" ] || sql "$source_port" "$source_pw" postgres reset <<< \
      "ALTER DATABASE \"$db\" RESET default_transaction_read_only;" > /dev/null
    [ -z "$created" ] || flyctl apps destroy "$TARGET" --yes  # fails harmlessly if it never came to be
    changed "the upgrade of $SOURCE to PostgreSQL $major failed before the switch; $SOURCE is in use and writable, the next run tries again"
  elif [ "$status" -ne 0 ] && [ -z "$reported" ]; then
    changed "the upgrade of $SOURCE to PostgreSQL $major failed after the switch to $TARGET, and switching back failed too: check DATABASE_URL of $APP by hand"
  fi
  [ "${#proxies[@]}" -eq 0 ] || kill "${proxies[@]}" 2> /dev/null
  flyctl agent stop > /dev/null 2>&1
  rm -rf "$FLY_HOME"
  trap - EXIT
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT TERM

# Call it after the assignment, never inside $(...): the line would become part of the value.
mask() { [ -z "${GITHUB_ACTIONS:-}" ] || echo "::add-mask::$1"; }
operator_password() {
  local pw
  pw=$(flyctl ssh console --app "$1" --command "sh -c 'echo \$OPERATOR_PASSWORD'" | tr -d '\r' | tail -1)
  [ -n "$pw" ] || { echo "no password of $1" >&2; return 1; }
  echo "$pw"
}
random_password() { od -An -tx1 -N24 /dev/urandom | tr -d ' \n'; }
proxy() {  # proxy <port> <cluster>; not through the function of lib.sh: $! must be flyctl itself
  HOME=$FLY_HOME command flyctl proxy "$1:5432" --app "$2" > /dev/null 2>&1 &
  proxies+=("$!")
  for ((i = 0; i < ${PROXY_TRIES:-30}; i++)); do
    (: < "/dev/tcp/127.0.0.1/$1") 2> /dev/null && return 0
    sleep 1
  done
  [ "${PROXY_TRIES:-30}" -eq 0 ] || { echo "the proxy to $2 does not answer on port $1" >&2; return 1; }
}
# The client tools of the new major version. The SQL comes on stdin, so that no password is in a
# command line; <step> names the call in the log (and for the fakes of the tests).
pg() {  # pg <port> <password> <tool> <args...>
  local port=$1 pw=$2; shift 2
  PGPASSWORD=$pw docker run --rm -i --network host -e PGPASSWORD "$(postgres_image)" \
    "$@" --host 127.0.0.1 --port "$port" --username postgres
}
sql() {  # sql <port> <password> <database> <step>
  pg "$1" "$2" psql --dbname "$3" -v ON_ERROR_STOP=1 -v step="$4" -At
}
# One line "<table> <rows>" per table, sorted, for the comparison of step 5.
counts() {
  sql "$1" "$2" "$db" count <<'SQL'
SELECT format('SELECT %L || '' '' || count(*) FROM %I.%I', n.nspname || '.' || c.relname, n.nspname, c.relname)
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE c.relkind IN ('r', 'p') AND n.nspname NOT IN ('pg_catalog', 'information_schema')
ORDER BY 1
\gexec
SQL
}
set_database_url() {  # set_database_url <cluster> <password>; on stdin, never on a command line
  printf 'DATABASE_URL=postgres://%s:%s@%s.flycast:5432/%s?sslmode=disable\n' "$user" "$2" "$1" "$db" \
    | flyctl secrets import --app "$APP" > /dev/null
}
healthy() {
  [ "$(flyctl machines list --app "$APP" --json | jq length)" -gt 0 ] || return 0  # no app to ask
  for ((i = 0; i < ${HEALTH_TRIES:-30}; i++)); do
    curl -fsS -o /dev/null "https://$APP.fly.dev/actuator/health" && return 0
    sleep "${HEALTH_DELAY:-10}"
  done
  return 1
}

running=$(db_major "$SOURCE")
memory=$(postgres_memory)
echo "upgrading $SOURCE (PostgreSQL ${running:-?}) to $TARGET (PostgreSQL $major)"

# 2. The new cluster, as reconcile.sh builds one, with its memory from the start: a change of the
# memory restarts the machine, which right after the switch would take the database away again.
created=1  # before the call: a create that fails half-way leaves the app behind
flyctl postgres create --name "$TARGET" --org "$FLY_ORG" --region "$REGION" --initial-cluster-size 1 \
  --image-ref "flyio/postgres-flex:$major" --vm-size shared-cpu-1x --vm-memory "$memory" --volume-size 1 > /dev/null
source_pw=$(operator_password "$SOURCE")
target_pw=$(operator_password "$TARGET")
mask "$source_pw"; mask "$target_pw"
proxy "$source_port" "$SOURCE"
proxy "$target_port" "$TARGET"
docker pull --quiet "$(postgres_image)" > /dev/null

# 3. Read-only from here on (a minute or two: the tools are pulled before, the data is small, the
# restart of the app at the switch takes the longest): new sessions cannot write, the open ones (the pool of the app) end.
readonly=1
sql "$source_port" "$source_pw" postgres readonly > /dev/null <<SQL
ALTER DATABASE "$db" SET default_transaction_read_only = on;
SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '$db' AND pid <> pg_backend_pid();
SQL

# 4. The user of the app owns the database and, through --role, everything that is restored.
app_pw=$(random_password)
mask "$app_pw"
sql "$target_port" "$target_pw" postgres create > /dev/null <<SQL
CREATE ROLE "$user" LOGIN PASSWORD '$app_pw';
CREATE DATABASE "$db" OWNER "$user";
SQL
pg "$source_port" "$source_pw" pg_dump --format custom --dbname "$db" \
  | pg "$target_port" "$target_pw" pg_restore --no-owner --no-privileges --role "$user" --exit-on-error --dbname "$db"

# 5. The same rows.
source_counts=$(counts "$source_port" "$source_pw")
target_counts=$(counts "$target_port" "$target_pw")
if [ -z "$source_counts" ] || [ "$source_counts" != "$target_counts" ]; then
  echo "the rows differ: $SOURCE / $TARGET" >&2
  diff <(echo "$source_counts") <(echo "$target_counts") >&2 || true
  exit 1
fi

# 6. The switch. From here on a failure switches back instead of undoing.
switched=1
set_database_url "$TARGET" "$app_pw"
if ! healthy; then
  back_pw=$(random_password)
  mask "$back_pw"
  sql "$source_port" "$source_pw" postgres back > /dev/null <<SQL
ALTER ROLE "$user" PASSWORD '$back_pw';
ALTER DATABASE "$db" RESET default_transaction_read_only;
SQL
  set_database_url "$SOURCE" "$back_pw"
  flyctl machine stop "$(flyctl machines list --app "$TARGET" --json | jq -r 'first | .id')" --app "$TARGET" > /dev/null
  reported=1
  changed "$APP did not become healthy on $TARGET (PostgreSQL $major): switched back to $SOURCE; $TARGET is stopped and kept for a look"
  exit 1
fi

# 7. The old cluster stops; it stays read-only, so it is never written again by mistake. A first
# snapshot of the new one, so that restore-check.sh finds one before the scheduled snapshots start.
flyctl volumes snapshots create "$(flyctl volumes list --app "$TARGET" --json | jq -r 'first | .id')" \
  --app "$TARGET" > /dev/null
flyctl machine stop "$(flyctl machines list --app "$SOURCE" --json | jq -r 'first | .id')" --app "$SOURCE" > /dev/null
changed "upgraded the Postgres of $APP from PostgreSQL ${running:-?} ($SOURCE) to $major ($TARGET); $SOURCE is stopped and removed after 30 days"

# shellcheck shell=bash
# Shared by the scripts in infra/. Source it after `set -euo pipefail`.

# The Fly API sometimes answers 401 "failed to get organization" to a valid token (seen in the
# integration test and in a nightly run). Every script here is "ensure X", so a call that failed
# with exactly that is repeated, three times at most; any other failure stops at once.
flyctl() {
  local err attempt=1 status
  err=$(mktemp)
  while :; do
    # FLY_HOME: a home of flyctl's own (its agent and WireGuard keys), see restore-check.sh.
    if HOME=${FLY_HOME:-$HOME} command flyctl "$@" 2> "$err"; then status=0; else status=$?; fi
    cat "$err" >&2
    if [ "$status" -eq 0 ] || [ "$attempt" -ge 3 ] || ! grep -q 'status 401' "$err"; then break; fi
    attempt=$((attempt + 1)); sleep "${FLYCTL_RETRY_DELAY:-10}"
  done
  rm -f "$err"
  return "$status"
}

# app_exists <app>: succeeds if the app is in the org. Stops the script when flyctl itself fails: a
# pipe into jq inside an `if` would take a failing flyctl for "does not exist" and go on.
app_exists() {
  local json
  json=$(flyctl apps list --org "$FLY_ORG" --json) || { echo "flyctl apps list failed" >&2; exit 1; }
  jq -e --arg a "$1" 'any(.[]; (.Name // .name) == $a)' <<< "$json" > /dev/null
}

# The PostgreSQL image of the harness (infra/postgres/Dockerfile) and the major version that
# production is to run (infra/postgres/production; reconcile.sh upgrades production to it, see
# postgres-upgrade.sh). POSTGRES_PRODUCTION_MAJOR stands in for the file in the integration test.
postgres_image() { sed -n 's/^FROM //p' "$(dirname "${BASH_SOURCE[0]}")/postgres/Dockerfile"; }
postgres_production_major() {
  if [ -n "${POSTGRES_PRODUCTION_MAJOR:-}" ]; then echo "$POSTGRES_PRODUCTION_MAJOR"; return; fi
  tr -d '[:space:]' < "$(dirname "${BASH_SOURCE[0]}")/postgres/production"
}

# The memory of the database in MB: mem_limit of the service db in compose.yaml, so the performance
# test runs with the memory of production.
postgres_memory() {
  local mb
  mb=$(awk '/^  [^ #]/ { db = ($1 == "db:") } db && $1 == "mem_limit:" { print $2 }' \
    "$(dirname "${BASH_SOURCE[0]}")/../compose.yaml" | sed -nE 's/^([0-9]+)m$/\1/p')
  [ -n "$mb" ] || { echo "compose.yaml has no mem_limit in MB (like 256m) for the service db" >&2; return 1; }
  echo "$mb"
}

# The Postgres clusters of an app: <app>-db, built from nothing, and <app>-db-<major>, built by an
# upgrade. The one whose machine is started is the one in use; an upgrade stops the old one and
# keeps it for 30 days (reconcile.sh removes it then).
db_clusters() {
  local json
  json=$(flyctl apps list --org "$FLY_ORG" --json) || { echo "flyctl apps list failed" >&2; exit 1; }
  jq -r --arg a "$1-db" '.[] | (.Name // .name) | select(. == $a or test("^" + $a + "-[0-9]+$"))' <<< "$json"
}
db_started() {
  local json
  json=$(flyctl machines list --app "$1" --json) || { echo "flyctl machines list --app $1 failed" >&2; exit 1; }
  jq -e 'any(.[]; .state == "started")' <<< "$json" > /dev/null
}
# active_db_app <app>: prints the cluster in use. Exit 1 when flyctl fails, 2 when none is started,
# 3 when more than one is (an upgrade that stopped half-way: only a human can tell which one
# DATABASE_URL names).
active_db_app() {
  local cluster clusters in_use=()
  clusters=$(db_clusters "$1") || return 1
  for cluster in $clusters; do
    if db_started "$cluster"; then in_use+=("$cluster"); fi
  done
  [ "${#in_use[@]}" -gt 0 ] || return 2
  [ "${#in_use[@]}" -eq 1 ] || { echo "${in_use[*]}"; return 3; }
  echo "${in_use[0]}"
}
# db_major <cluster>: the major version that the cluster runs, empty when it cannot be read.
db_major() {
  flyctl ssh console --app "$1" --command "postgres --version" 2> /dev/null \
    | tr -d '\r' | sed -nE 's/^postgres \(PostgreSQL\) ([0-9]+).*/\1/p' | tail -1 || true
}

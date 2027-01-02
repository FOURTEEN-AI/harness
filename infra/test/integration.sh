#!/usr/bin/env bash
# Builds a copy of production next to it, breaks it, checks that reconcile.sh repairs it, restores a
# snapshot and removes the copy. Real Fly, real IONOS: the part of the test
# that the fakes of run.sh cannot give. With IONOS_API_KEY it also creates, breaks and repairs the
# DNS record of the copy and removes it again.
# With build/libs/notes.jar also a deploy.
# Needs: FLY_API_TOKEN (org token) or a flyctl that is logged in, FLY_ORG. Takes a few minutes.
set -euo pipefail
cd "$(dirname "$0")/../.."
source infra/lib.sh
: "${FLY_ORG:?}"
export APP=${APP:-harness-infratest-${GITHUB_RUN_ID:-$RANDOM$RANDOM}}
export LOGIN_NAME=test LOGIN_PASSWORD=test-not-real
# The copy starts one major version below the file, so that step 7 can upgrade it.
target_major=$(postgres_production_major)
memory=$(postgres_memory)
export POSTGRES_PRODUCTION_MAJOR=$((target_major - 1))
REPORT=$(mktemp)
export DOMAIN="" REPORT
zone=fourteen-it.de
dns=https://api.hosting.ionos.com/dns/v1
ionos() { curl -fsS -H "X-API-Key: $IONOS_API_KEY" -H "Content-Type: application/json" "$@"; }
zone_id() { ionos "$dns/zones" | jq -r --arg z "$zone" '.[] | select(.name == $z) | .id'; }
record() { ionos "$dns/zones/$(zone_id)" | jq -c --arg d "$APP.$zone" '[.records[]? | select(.name == $d)] | first // empty'; }

destroy() { if app_exists "$1"; then flyctl apps destroy "$1" --yes; fi; }
cleanup() {
  status=$?
  set +e
  if [ -n "${IONOS_API_KEY:-}" ] && id=$(record | jq -r '.id // empty') && [ -n "$id" ]; then ionos -X DELETE "$dns/zones/$(zone_id)/records/$id"; fi
  destroy "$APP-restore"; destroy "$APP"; destroy "$APP-db"; destroy "$APP-db-$target_major"
  [ $status -eq 0 ] && echo "integration test passed" || echo "integration test FAILED"
  exit $status
}
trap cleanup EXIT
fail() { echo "FAIL: $*" >&2; echo "report:" >&2; cat "$REPORT" >&2; exit 1; }
expect_report() { grep -q -- "$1" "$REPORT" || fail "the report has no line matching: $1"; }
# "|| return": where the caller handles the failure, set -e is off and the last echo would hide it.
reconcile() { : > "$REPORT"; echo "::group::reconcile"; infra/reconcile.sh || return; echo "::endgroup::"; }
db_machine() { flyctl machines list --app "$APP-db" --json | jq -r 'first | .id'; }
db_memory() { flyctl machines list --app "$APP-db" --json | jq -r 'first | .config.guest.memory_mb'; }
psql_in() { flyctl ssh console --app "${DB:-$APP-db}" --command "sh -c 'psql postgres://postgres:\$OPERATOR_PASSWORD@localhost:5432/${APP//-/_} -c \"$1\"'"; }

# Leftovers of a run that died before its cleanup.
for old in $(flyctl apps list --org "$FLY_ORG" --json | jq -r '.[] | (.Name // .name)' | grep -E '^harness-infratest-[0-9]+(-db(-[0-9]+)?|-restore)?$' || true); do
  [[ "$old" == "$APP" || "$old" == "$APP-db"* || "$old" == "$APP-restore" ]] || { echo "removing leftover $old"; flyctl apps destroy "$old" --yes; }
done

echo "== 1. from nothing"
# Fly sometimes times out while it creates the Postgres and leaves a half-made app behind. Only then
# that app goes and a second run creates it again, once; it adds to the report of the first.
if ! reconcile; then
  echo "::endgroup::"
  expect_report 'allocated a shared IPv4 address'  # the step before the Postgres
  if grep -q 'created Postgres' "$REPORT"; then fail "reconcile.sh failed after it created the Postgres"; fi
  echo "::warning::could not create the Postgres $APP-db, trying once more"
  destroy "$APP-db"
  infra/reconcile.sh
fi
expect_report 'created app'; expect_report 'created Postgres'; expect_report 'attached'
expect_report 'allocated an IPv6 address'; expect_report 'allocated a shared IPv4 address'
app_exists "$APP" && app_exists "$APP-db" || fail "app or database missing"
[ "$(db_memory)" = "$memory" ] || fail "memory of the database is $(db_memory)"

echo "== 2. a second run changes nothing"
reconcile
[ ! -s "$REPORT" ] || fail "the second run changed something"

echo "== 3. drift is repaired"
flyctl machine update "$(db_machine)" --app "$APP-db" --vm-memory $((memory + 256)) --yes > /dev/null
for _ in 1 2; do flyctl machine run nginx:alpine --app "$APP" --region fra --vm-memory 256 > /dev/null; done
[ "$(flyctl machines list --app "$APP" --json | jq length)" -eq 2 ] || fail "no second machine to repair"
reconcile
expect_report 'memory of'; expect_report 'extra machine'
[ "$(db_memory)" = "$memory" ] || fail "memory of the database is $(db_memory)"
[ "$(flyctl machines list --app "$APP" --json | jq length)" -eq 1 ] || fail "more than one machine left"
reconcile
[ ! -s "$REPORT" ] || fail "the run after the repair changed something"

echo "== 4. a snapshot can be restored"
psql_in "create table if not exists note (id int, text text)" > /dev/null
psql_in "insert into note values (1, chr(120))" > /dev/null
volume=$(flyctl volumes list --app "$APP-db" --json | jq -r 'first | .id')
flyctl volumes snapshots create "$volume" --app "$APP-db" > /dev/null
for _ in $(seq 30); do
  [ "$(flyctl volumes snapshots list "$volume" --app "$APP-db" --json | jq '[.[] | select(.status == "created")] | length')" -gt 0 ] && break
  sleep 10
done
# The copy here has a table of its own, not the schema of the app: it is dumped, not migrated.
dump=$(mktemp)
DUMP=$dump infra/restore-check.sh
app_exists "$APP-restore" && fail "the scratch database is still there"
grep -q 'TABLE DATA public note ' <<< "$(docker run --rm -i "$(postgres_image)" pg_restore --list < "$dump")" \
  || fail "the dump of the copy has no data of the table note"
rm -f "$dump"

if [ -n "${IONOS_API_KEY:-}" ]; then
  echo "== 5. the DNS record and the certificate"
  export DOMAIN=$APP.$zone
  # Only the fields we write (the SOA serial grows with every change), and not the records of a copy that another run builds meanwhile.
  others() { ionos "$dns/zones/$(zone_id)" | jq -S -c --arg d "$DOMAIN" '[.records[]? | select(.type != "SOA" and .name != $d and (.name | test("^notes-infratest-") | not)) | {name, type, content, ttl, prio, disabled}] | sort_by(.name, .type, .content)'; }
  others_before=$(others)
  reconcile
  expect_report 'created CNAME'; expect_report 'added the certificate'
  [ "$(record | jq -r '.content | rtrimstr(".")')" = "$APP.fly.dev" ] || fail "wrong record: $(record)"
  ionos -X PUT "$dns/zones/$(zone_id)/records/$(record | jq -r .id)" \
    -d '{"content":"wrong.example.com","ttl":3600,"prio":0,"disabled":false}' > /dev/null
  reconcile
  expect_report 'pointed to wrong.example.com'
  [ "$(record | jq -r '.content | rtrimstr(".")')" = "$APP.fly.dev" ] || fail "record not repaired: $(record)"
  reconcile
  [ ! -s "$REPORT" ] || fail "the run after the DNS repair changed something"
  [ "$(others)" = "$others_before" ] || fail "a record other than $DOMAIN changed (SOA excluded)"
else
  echo "== 5. skipped (no IONOS_API_KEY)"
fi

echo "== 6. a deploy shows the app"
if [ -f build/libs/notes.jar ]; then
  # Step 4 made the table as postgres; the app has its own user and creates its table itself.
  psql_in "drop table if exists note" > /dev/null
  flyctl deploy --app "$APP" --remote-only --ha=false
  # The machine that step 3 left is nginx, older than the one of the deploy: step 5 of reconcile.sh
  # keeps the oldest and would destroy the app in step 7. It goes after the deploy, not before: with
  # no machine at all, flyctl deploy allocates no IP address and the copy cannot be reached.
  for id in $(flyctl machines list --app "$APP" --json | jq -r '.[] | select(.config.metadata.fly_process_group != "app") | .id'); do
    flyctl machines destroy "$id" --app "$APP" --force > /dev/null
  done
  ok=
  for _ in $(seq 20); do
    code=$(curl -s -o /dev/null -w '%{http_code}' -u "$LOGIN_NAME:$LOGIN_PASSWORD" "https://$APP.fly.dev/api/notes" || true)
    [ "$code" = 200 ] && { ok=1; break; }
    sleep 6
  done
  [ -n "$ok" ] || { flyctl logs --app "$APP" --no-tail 2>&1 | grep -vE "^\S* *app\[.*\]\s+at |^\s+at " | tail -40 >&2; fail "the deployed copy does not answer /api/notes (last status $code)"; }
else
  echo "skipped (no build/libs/notes.jar)"
fi

echo "== 7. an upgrade of PostgreSQL moves the data to a new cluster"
if [ -f build/libs/notes.jar ]; then
  rows() { DB=$1 psql_in "select count(*) from flyway_schema_history" | tr -d '\r' | grep -E '^ *[0-9]+ *$' | tr -d ' '; }
  before=$(rows "$APP-db")
  [ "${before:-0}" -gt 0 ] || fail "the copy has no rows in flyway_schema_history before the upgrade"
  unset POSTGRES_PRODUCTION_MAJOR
  reconcile
  expect_report "upgraded the Postgres of $APP from PostgreSQL $((target_major - 1))"
  [ "$(active_db_app "$APP")" = "$APP-db-$target_major" ] || fail "the cluster in use is $(active_db_app "$APP" || true)"
  [ "$(db_major "$APP-db-$target_major")" = "$target_major" ] || fail "the new cluster does not run PostgreSQL $target_major"
  [ "$(rows "$APP-db-$target_major")" = "$before" ] || fail "the rows of flyway_schema_history differ after the upgrade"
  # The app may be stopped (auto_stop_machines) and start on this request, as in step 6.
  ok=
  for _ in $(seq 20); do
    code=$(curl -s -o /dev/null -w '%{http_code}' -u "$LOGIN_NAME:$LOGIN_PASSWORD" "https://$APP.fly.dev/api/notes" || true)
    [ "$code" = 200 ] && { ok=1; break; }
    sleep 6
  done
  [ -n "$ok" ] || fail "the copy does not answer /api/notes after the upgrade (last status $code)"
  # The upgrade made the new cluster as reconcile.sh wants it: the next run changes nothing, and so
  # nothing restarts the database right after the switch.
  reconcile
  [ ! -s "$REPORT" ] || fail "the run after the upgrade changed something"
else
  echo "skipped (no build/libs/notes.jar: without the app there is no health to switch on)"
fi

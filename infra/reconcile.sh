#!/usr/bin/env bash
# Builds production from nothing and repairs what drifted. Every step is
# "ensure X" and safe to run again. Appends one line per change to REPORT.
# Needs: FLY_API_TOKEN (org token), FLY_ORG, LOGIN_NAME, LOGIN_PASSWORD, IONOS_API_KEY. Parameters, so that a copy can be built next to production: APP, DOMAIN
# (empty = no DNS and certificate), REPORT.
set -euo pipefail
cd "$(dirname "$0")/.."
source infra/lib.sh
: "${FLY_ORG:?}" "${LOGIN_NAME:?}" "${LOGIN_PASSWORD:?}"
APP=${APP:-harness-fourteen-it}
DB_APP=$APP-db
DOMAIN=${DOMAIN-harness.fourteen-it.de}
REGION=${REGION:-fra}
REPORT=${REPORT:-/dev/null}
changed() { echo "$*"; echo "- $*" >> "$REPORT"; }

# 1. The app.
if ! app_exists "$APP"; then
  flyctl apps create "$APP" --org "$FLY_ORG"
  changed "created app $APP"
fi

# The public addresses: an IPv6 (dedicated, free) and an IPv4 (shared, free; a dedicated one costs).
# flyctl deploy allocates them only on the first launch of an app, and only when it has a machine
# then, so an app built here could otherwise end up without any (the integration test saw it).
ips=$(flyctl ips list --app "$APP" --json)
types=$(jq -c '[.[] | (.Type // .type // "")]' <<< "$ips")
# Addresses whose types this does not know: a changed format of flyctl, not missing addresses. Then
# nothing is allocated, or every run would add some.
if jq -e 'length > 0 and all(.[]; test("^(shared_v4|v4|v6|private_v6)$") | not)' <<< "$types" > /dev/null; then
  changed "could not read the IP addresses of $APP (types: $types)"
else
  if ! jq -e 'index("v6")' <<< "$types" > /dev/null; then
    flyctl ips allocate-v6 --app "$APP" > /dev/null
    changed "allocated an IPv6 address for $APP"
  fi
  if ! jq -e 'any(.[]; test("^(shared_)?v4$"))' <<< "$types" > /dev/null; then
    flyctl ips allocate-v4 --shared --app "$APP" > /dev/null
    changed "allocated a shared IPv4 address for $APP"
  fi
fi

# 2. The Postgres cluster: one small machine, 1 GB volume, the memory of compose.yaml, snapshots for 30 days.
# The output holds credentials, so it is dropped; the app gets its own user in step 3. The cluster in
# use is the one whose machine is started (db_clusters in lib.sh): <app>-db, or <app>-db-<major>
# after an upgrade. A cluster on an older major version than infra/postgres/production is upgraded
# (postgres-upgrade.sh: a move to a new cluster); on a newer one it is reported, there is no way back.
memory=$(postgres_memory)
if [ -z "$(db_clusters "$APP")" ]; then
  flyctl postgres create --name "$DB_APP" --org "$FLY_ORG" --region "$REGION" \
    --initial-cluster-size 1 --image-ref "flyio/postgres-flex:$(postgres_production_major)" \
    --vm-size shared-cpu-1x --vm-memory "$memory" --volume-size 1 > /dev/null
  changed "created Postgres $DB_APP"
  status=0; active=$DB_APP
else
  status=0; active=$(active_db_app "$APP") || status=$?
fi
case $status in
  0) DB_APP=$active ;;
  1) echo "could not list the Postgres clusters of $APP" >&2; exit 1 ;;
  2) changed "no Postgres cluster of $APP is started ($(db_clusters "$APP" | xargs))"; DB_APP= ;;
  *) changed "more than one Postgres cluster of $APP is started ($active): an upgrade stopped half-way, see infra/postgres-upgrade.sh"; DB_APP= ;;
esac
if [ -n "$DB_APP" ]; then
  running=$(db_major "$DB_APP")
  wanted=$(postgres_production_major)
  if [ -z "$running" ]; then
    changed "could not read the PostgreSQL version of $DB_APP"
  elif [ "$running" -lt "$wanted" ]; then
    # The script reports for itself; a failure must not stop the other steps.
    SOURCE=$DB_APP infra/postgres-upgrade.sh && DB_APP=$APP-db-$wanted || true
  elif [ "$running" -gt "$wanted" ]; then
    changed "$DB_APP runs PostgreSQL $running, infra/postgres/production says $wanted: there is no downgrade"
  fi
fi
if [ -n "$DB_APP" ]; then
  machine=$(flyctl machines list --app "$DB_APP" --json | jq -r 'first | .id')
  if [ "$(flyctl machines list --app "$DB_APP" --json | jq -r 'first | .config.guest.memory_mb')" != "$memory" ]; then
    flyctl machine update "$machine" --app "$DB_APP" --vm-memory "$memory" --yes
    changed "set the memory of $DB_APP to $memory MB"
  fi
  volumes=$(flyctl volumes list --app "$DB_APP" --json)
  volume=$(jq -r 'first | .id' <<< "$volumes")
  if [ "$(jq -r 'first | .snapshot_retention // empty' <<< "$volumes")" != 30 ]; then
    flyctl volumes update "$volume" --app "$DB_APP" --scheduled-snapshots --snapshot-retention 30 > /dev/null
    changed "set the snapshot retention of $DB_APP to 30 days"
  fi
fi

# 3. The connection and the secrets. GitHub is the one place a secret is changed; staged secrets
# take effect with the next deploy.
secrets=$(flyctl secrets list --app "$APP" --json)
if [ -n "$DB_APP" ] && ! jq -e 'any(.[]; (.Name // .name) == "DATABASE_URL")' <<< "$secrets" > /dev/null; then
  flyctl postgres attach "$DB_APP" --app "$APP" > /dev/null  # the output holds DATABASE_URL
  changed "attached $APP to $DB_APP"
fi
# A value cannot be read back, so only a missing secret is reported; a rotation is not drift.
for name in SPRING_SECURITY_USER_NAME SPRING_SECURITY_USER_PASSWORD; do
  if ! jq -e --arg n "$name" 'any(.[]; (.Name // .name) == $n)' <<< "$secrets" > /dev/null; then
    changed "$name was not set on $APP"
  fi
done
flyctl secrets set --app "$APP" --stage \
  SPRING_SECURITY_USER_NAME="$LOGIN_NAME" SPRING_SECURITY_USER_PASSWORD="$LOGIN_PASSWORD" > /dev/null

# 4. The DNS record and the certificate.
if [ -n "$DOMAIN" ]; then
  out=$(DOMAIN="$DOMAIN" TARGET="$APP.fly.dev" infra/dns.sh)
  [ -z "$out" ] || changed "$out"
  certs=$(flyctl certs list --app "$APP" --json)
  if ! jq -e --arg d "$DOMAIN" 'any(.[]; (.hostname // .Hostname) == $d)' <<< "$certs" > /dev/null; then
    flyctl certs add "$DOMAIN" --app "$APP"
    flyctl certs check "$DOMAIN" --app "$APP" > /dev/null  # asks Fly to look at the DNS record now
    changed "added the certificate for $DOMAIN"
  fi
fi

# 5. Exactly one app machine. A deploy with --ha=false creates one (tested), so an extra one is
# drift, e.g. made by hand. The oldest stays.
# Runs in the concurrency group of the deploy, so no rolling deploy is under way.
ids=$(flyctl machines list --app "$APP" --json | jq -r 'sort_by(.created_at) | .[1:][] | .id')
for id in $ids; do
  flyctl machines destroy "$id" --app "$APP" --force
  changed "destroyed the extra machine $id of $APP"
done

# 6. No scratch database left over. restore-check.sh removes its scratch (a copy of production) at
# the end, but not when the job is killed (timeout, cancel, a dead runner), and every run has a
# scratch of its own name, so no later run finds it. Runs of migrate-copy.yml may overlap, so only
# a scratch whose machine is older than SCRATCH_MAX_AGE (seconds; the job stops after 30 minutes)
# is removed. One without a machine is left alone (it may be under creation) and reported.
max_age=${SCRATCH_MAX_AGE:-7200}
scratches=$(flyctl apps list --org "$FLY_ORG" --json \
  | jq -r --arg p "$APP-restore" '.[] | (.Name // .name) | select(. == $p or startswith($p + "-"))')
for scratch in $scratches; do
  started=$(flyctl machines list --app "$scratch" --json \
    | jq -r '[.[].created_at | sub("\\.[0-9]+"; "") | fromdateiso8601] | min // empty')
  if [ -z "$started" ]; then
    changed "the scratch database $scratch has no machine; remove it by hand if it stays"
  elif [ $(($(date +%s) - started)) -gt "$max_age" ]; then
    flyctl apps destroy "$scratch" --yes
    changed "destroyed the left-over scratch database $scratch"
  fi
done

# 7. No old cluster left over. An upgrade stops the cluster it moved away from and keeps it for 30
# days, as long as the snapshots of the new one go back (DB_RETENTION, seconds). A started one is not
# touched: that is the one in use, or a state that step 2 reports. Without a cluster in use, nothing
# is removed.
retention=${DB_RETENTION:-2592000}
[ -z "$DB_APP" ] || for cluster in $(db_clusters "$APP"); do
  [ "$cluster" != "$DB_APP" ] || continue
  machines=$(flyctl machines list --app "$cluster" --json)
  jq -e 'length > 0 and all(.[]; .state == "stopped")' <<< "$machines" > /dev/null || continue
  stopped=$(jq -r '[.[].updated_at | sub("\\.[0-9]+"; "") | fromdateiso8601] | max' <<< "$machines")
  if [ $(($(date +%s) - stopped)) -gt "$retention" ]; then
    flyctl apps destroy "$cluster" --yes
    changed "destroyed the old Postgres cluster $cluster, stopped since $(date -u -d "@$stopped" +%F)"
  fi
done

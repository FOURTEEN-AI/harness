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

# 2. The Postgres cluster: one small machine, 1 GB volume, 512 MB RAM, snapshots for 30 days.
# The output holds credentials, so it is dropped; the app gets its own user in step 3.
if ! app_exists "$DB_APP"; then
  flyctl postgres create --name "$DB_APP" --org "$FLY_ORG" --region "$REGION" \
    --initial-cluster-size 1 --image-ref "flyio/postgres-flex:$(postgres_production_major)" \
    --vm-size shared-cpu-1x --volume-size 1 > /dev/null
  changed "created Postgres $DB_APP"
fi
machine=$(flyctl machines list --app "$DB_APP" --json | jq -r 'first | .id')
if [ "$(flyctl machines list --app "$DB_APP" --json | jq -r 'first | .config.guest.memory_mb')" != 512 ]; then
  flyctl machine update "$machine" --app "$DB_APP" --vm-memory 512 --yes
  changed "set the memory of $DB_APP to 512 MB"
fi
# The major version that runs is not repaired: an upgrade is a migration (dump and restore). A
# difference from infra/postgres/production is reported, so that the file stays true; the pull
# requests of Dependabot for a new version wait for it (PostgresVersionTest).
running=$(flyctl ssh console --app "$DB_APP" --command "postgres --version" 2> /dev/null \
  | tr -d '\r' | sed -nE 's/^postgres \(PostgreSQL\) ([0-9]+).*/\1/p' | tail -1 || true)
if [ -z "$running" ]; then
  changed "could not read the PostgreSQL version of $DB_APP"
elif [ "$running" != "$(postgres_production_major)" ]; then
  changed "$DB_APP runs PostgreSQL $running, infra/postgres/production says $(postgres_production_major)"
fi
volumes=$(flyctl volumes list --app "$DB_APP" --json)
volume=$(jq -r 'first | .id' <<< "$volumes")
if [ "$(jq -r 'first | .snapshot_retention // empty' <<< "$volumes")" != 30 ]; then
  flyctl volumes update "$volume" --app "$DB_APP" --scheduled-snapshots --snapshot-retention 30 > /dev/null
  changed "set the snapshot retention of $DB_APP to 30 days"
fi

# 3. The connection and the secrets. GitHub is the one place a secret is changed; staged secrets
# take effect with the next deploy.
secrets=$(flyctl secrets list --app "$APP" --json)
if ! jq -e 'any(.[]; (.Name // .name) == "DATABASE_URL")' <<< "$secrets" > /dev/null; then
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

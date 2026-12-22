#!/usr/bin/env bash
# Production runs PostgreSQL on Fly in the image flyio/postgres-flex:<major>, and infra/reconcile.sh
# upgrades production to the major version of infra/postgres/production
# (infra/postgres-upgrade.sh). Fly publishes a new major version later than PostgreSQL itself: a
# version without an image would pass the tests (they run on postgres:<major>) and leave
# production behind, with a drift issue that stays open. So the version must exist on Fly before
# the merge.
# Asks Docker Hub for the tag. 404: fails with the finding. Another answer: asks again, three times
# at most, then fails (a check that cannot ask does not pass).
# For the tests: FLY_IMAGE_RETRY_DELAY (seconds), POSTGRES_PRODUCTION_MAJOR (see infra/lib.sh).
set -euo pipefail
cd "$(dirname "$0")/.."
source infra/lib.sh
major=$(postgres_production_major)
image=flyio/postgres-flex:$major
url=https://hub.docker.com/v2/repositories/flyio/postgres-flex/tags/$major

for attempt in 1 2 3; do
  code=$(curl -sS -o /dev/null -w '%{http_code}' "$url" || true)
  case $code in
    200)
      echo "postgres-fly-image: $image exists"
      exit 0 ;;
    404)
      echo "postgres-fly-image: $image does not exist (yet): infra/postgres/production names PostgreSQL $major," >&2
      echo "postgres-fly-image: but production cannot be upgraded to it. Wait until Fly publishes the image." >&2
      exit 1 ;;
  esac
  echo "postgres-fly-image: Docker Hub answered '${code:-nothing}' (attempt $attempt of 3)" >&2
  [ "$attempt" -eq 3 ] || sleep "${FLY_IMAGE_RETRY_DELAY:-10}"
done
echo "postgres-fly-image: could not ask Docker Hub whether $image exists" >&2
exit 1

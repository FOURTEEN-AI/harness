#!/usr/bin/env bash
# DAST: attacks the running application from the outside with OWASP ZAP. Starts the production
# image (compose.yaml: the jar plus a Postgres, like on Fly) and runs two scans against it, logged
# in with the dev login of compose.yaml:
#   - the API scan: ZAP reads the API description that OpenApiSpecTest writes
#     (build/openapi/openapi.json) and attacks every operation actively (injection, XSS, ...);
#   - the baseline scan: ZAP crawls the page and judges what it sees passively (headers, cookies,
#     leaked information). No attack.
# Every finding fails, unless .github/zap-rules.tsv ignores its rule with a reason. Needs Docker, the
# jar (./gradlew bootJar) and the API description (./gradlew test). Reports: build/zap/.
#   dast.sh                   the two scans
#   RULES=<file> dast.sh      another rules file (for dast.test.sh)
set -euo pipefail
cd "$(dirname "$0")/.."

zap=$(sed -n 's/^FROM //p' .github/dast/Dockerfile)
[ -n "$zap" ] || { echo "dast: no FROM line in .github/dast/Dockerfile" >&2; exit 1; }
project=dast
out=build/zap
rules=${RULES:-.github/zap-rules.tsv}
for f in build/libs/notes.jar build/openapi/openapi.json "$rules"; do
  [ -f "$f" ] || { echo "dast: $f is missing (./gradlew bootJar test)" >&2; exit 1; }
done

rm -rf "$out"
mkdir -p "$out"
cp build/openapi/openapi.json "$out/"
cp "$rules" "$out/rules.tsv"
# The scan runs as the user zap (1000) and writes its reports into this directory.
chmod 777 "$out"

# The scan reaches the application through the Docker network, so the published port 8080 is not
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
zap_run() { docker run --rm --network "$network" -v "$PWD/$out:/zap/wrk:rw" "$@"; }

echo "dast: waiting for the application"
for _ in $(seq 60); do
  zap_run --entrypoint curl "$zap" -fsS -o /dev/null http://app:8080/actuator/health 2> /dev/null && break
  sleep 2
done
zap_run --entrypoint curl "$zap" -fsS -o /dev/null http://app:8080/actuator/health

# Login and CSRF for every request of ZAP. The login is HTTP Basic (dev:dev, compose.yaml). A write
# needs the CSRF cookie XSRF-TOKEN and the same value in the header X-XSRF-TOKEN
# (SecurityConfiguration); without them every POST would be refused with 403 and the attack would
# never get past the filter.
header() { # index, name, value
  printf '%s\0' -config "replacer.full_list($1).description=$2" -config "replacer.full_list($1).enabled=true" \
    -config "replacer.full_list($1).matchtype=REQ_HEADER" -config "replacer.full_list($1).matchstr=$2" \
    -config "replacer.full_list($1).regex=false" -config "replacer.full_list($1).replacement=$3"
}
mapfile -d '' zap_config < <(
  header 0 Authorization "Basic $(printf 'dev:dev' | base64)"
  header 1 Cookie 'XSRF-TOKEN=dast'
  header 2 X-XSRF-TOKEN dast
)
zap_options=$(printf "'%s' " "${zap_config[@]}")

# ZAP exits with 0 (no finding), 1 (a FAIL rule), 2 (a WARN finding) or 3 (the scan itself failed).
# Every rule counts as a failure (the rules file lists only exceptions), so 2 fails like 1.
status=0
scan() { # name, command and arguments
  local name=$1 code=0
  shift
  zap_run "$zap" "$@" -c rules.tsv -r "$name.html" -J "$name.json" -z "$zap_options" || code=$?
  echo "dast: $name scan exit status $code"
  [ "$code" -eq 0 ] || status=1
}
scan api zap-api-scan.py -t openapi.json -f openapi -O http://app:8080
scan baseline zap-baseline.py -t http://app:8080/
exit "$status"

#!/usr/bin/env bash
# DAST: attacks the running application from the outside with OWASP ZAP. Starts the production
# image (compose.yaml: the jar plus a Postgres, like on Fly) and runs three scans against it at the
# same time, logged in with the dev login of compose.yaml:
#   - the API scan: ZAP reads the API description that OpenApiSpecTest writes
#     (build/openapi/openapi.json) and attacks every operation actively (injection, XSS, ...);
#   - the baseline scan: ZAP crawls the page and judges what it sees passively (headers, cookies,
#     leaked information). No attack;
#   - the DOM XSS scan (.github/dast/dom-xss.yaml): ZAP attacks the script of the pages in a browser. A
#     scan of its own, because the rule is slow and has nothing to find in the JSON of the API. It
#     opens every page that .github/dast-pages.sh lists; that script fails for a page it cannot list.
# Every finding fails, unless .github/zap-rules.tsv ignores its rule with a reason. Needs Docker, the
# jar (./gradlew bootJar) and the API description (./gradlew test). Reports: build/zap/.
#   dast.sh                   the three scans
#   RULES=<file> dast.sh      another rules file (for dast.test.sh)
#   DOM_PAGE=<file> dast.sh   the DOM XSS scan attacks a site with this HTML file as its second page, not
#                             the application (for dast.test.sh)
set -euo pipefail
cd "$(dirname "$0")/.."

zap=$(sed -n 's/^FROM //p' .github/dast/Dockerfile)
[ -n "$zap" ] || { echo "dast: no FROM line in .github/dast/Dockerfile" >&2; exit 1; }
project=dast
label=de.fourteen.dast
out=build/zap
rules=${RULES:-.github/zap-rules.tsv}
for f in build/libs/notes.jar build/openapi/openapi.json "$rules"; do
  [ -f "$f" ] || { echo "dast: $f is missing (./gradlew bootJar test)" >&2; exit 1; }
done
pages=$(.github/dast-pages.sh)

rm -rf "$out"
mkdir -p "$out"
cp build/openapi/openapi.json "$out/"
cp "$rules" "$out/rules.tsv"
# With a rules file the API scan runs every active rule of ZAP, also the one of the DOM XSS scan.
{ cat "$rules"; printf '40026\tIGNORE\tDOM XSS, which has a scan of its own\n'; } > "$out/api-rules.tsv"
# The scan runs as the user zap (1000) and writes its reports into this directory.
chmod 777 "$out"

# The scan reaches the application through the Docker network, so the published port 8080 is not
# needed (and may be taken on a workstation).
# The DOM XSS scan clicks every button, also the one that deletes a note, and takes longer the more
# notes there are. So it has an application and a database of its own (dom-app, dom-db).
cat > "$out/compose.override.yaml" <<EOF
services:
  app:
    ports: !reset []
  dom-db:
    extends: {file: $PWD/compose.yaml, service: db}
  dom-app:
    extends: {file: $PWD/compose.yaml, service: app}
    ports: !reset []
    depends_on: !override
      dom-db: {condition: service_healthy}
    environment:
      DATABASE_URL: postgres://postgres:pw@dom-db:5432/postgres?sslmode=disable
EOF
compose=(docker compose -p "$project" -f compose.yaml -f "$out/compose.override.yaml")
cleanup() {
  docker ps -aq --filter "label=$label" | xargs -r docker rm -f > /dev/null 2>&1 || true
  "${compose[@]}" logs app > "$out/app.log" 2>&1 || true
  "${compose[@]}" down -v > /dev/null 2>&1 || true
}
trap cleanup EXIT
"${compose[@]}" up -d --build

network="${project}_default"
zap_run() { docker run --rm --label "$label" --network "$network" -v "$PWD/$out:/zap/wrk:rw" "$@"; }

echo "dast: waiting for the application"
for host in app dom-app; do
  for _ in $(seq 60); do
    zap_run --entrypoint curl "$zap" -fsS -o /dev/null "http://$host:8080/actuator/health" 2> /dev/null && break
    sleep 2
  done
  zap_run --entrypoint curl "$zap" -fsS -o /dev/null "http://$host:8080/actuator/health"
done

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
scan() { # name, rules file, command and arguments
  local name=$1 rules=$2 code=0
  shift 2
  zap_run "$zap" "$@" -c "$rules" -r "$name.html" -J "$name.json" -z "$zap_options" || code=$?
  echo "dast: $name scan exit status $code"
  [ "$code" -eq 0 ]
}

# ZAP skips the rule and still reports success if the browser does not start, so the log must show
# that the rule ran. -silent: no update of the add-ons, the rule is the one of the pinned image.
# The add-on client is removed: it waits more than 10 s for an extension of the browser that the rule
# does not need.
dom_xss() {
  local code=0 log=$out/dom-xss.log
  # shellcheck disable=SC2016 # expanded in the container
  zap_run -e SITE="$site" --entrypoint sh "$zap" -c \
    'code=0; "$@" || code=$?; cp /home/zap/.ZAP/zap.log /zap/wrk/dom-xss.log; exit "$code"' _ \
    zap.sh -cmd -silent -autorun /zap/wrk/dom-xss.yaml -addonuninstall client "${zap_config[@]}" || code=$?
  echo "dast: dom-xss scan exit status $code"
  [ "$code" -eq 0 ] || return 1
  if grep 'failed to start browser' "$log" || ! grep -q 'completed host/plugin .*DomXssScanRule .* with [1-9]' "$log"; then
    echo "dast: the DOM XSS rule did not run"
    return 1
  fi
  jq -e '[.site[].alerts[] | select(.pluginid == "40026")] == []' "$out/dom-xss.json" > /dev/null || {
    echo "FAIL-NEW: Cross Site Scripting (DOM Based) [40026]"
    jq -r '.site[].alerts[] | select(.pluginid == "40026") | .instances[] | "\t\(.uri) \(.attack)"' "$out/dom-xss.json"
    return 1
  }
  echo "PASS: Cross Site Scripting (DOM Based) [40026]"
}

# One note, so that the page also shows what it draws for a note.
site=http://dom-app:8080
zap_run --entrypoint curl "$zap" -fsS -o /dev/null -u dev:dev -b XSRF-TOKEN=dast -H 'X-XSRF-TOKEN: dast' \
  --json '{"text":"dast"}' "$site/api/notes"
if [ -n "${DOM_PAGE:-}" ]; then
  mkdir "$out/page"
  echo '<!doctype html><title>First page</title>' > "$out/page/index.html"
  cp "$DOM_PAGE" "$out/page/second.html"
  zap_run -d --network-alias page --entrypoint python3 "$zap" -m http.server 8000 -d /zap/wrk/page > /dev/null
  site=http://page:8000
  pages=$'/\n/second.html'
fi
# The plan of the scan with one request for each page.
echo "dast: the DOM XSS scan opens ${pages//$'\n'/ }"
while IFS= read -r page; do
  printf '      - {url: "%s%s", method: GET, responseCode: 200}\n' "$site" "$page"
done <<< "$pages" > "$out/requests.yaml"
sed -e "/# PAGES/{r $out/requests.yaml" -e 'd}' .github/dast/dom-xss.yaml > "$out/dom-xss.yaml"

# The scans run at the same time; the output of each is printed in one piece.
scan api api-rules.tsv zap-api-scan.py -t openapi.json -f openapi -O http://app:8080 > "$out/api.out" 2>&1 &
api=$!
scan baseline rules.tsv zap-baseline.py -t http://app:8080/ > "$out/baseline.out" 2>&1 &
baseline=$!
dom_xss > "$out/dom-xss.out" 2>&1 &
dom=$!

status=0
wait "$dom" || status=1
cat "$out/dom-xss.out"
wait "$baseline" || status=1
cat "$out/baseline.out"
wait "$api" || status=1
cat "$out/api.out"
exit "$status"

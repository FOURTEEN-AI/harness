#!/usr/bin/env bash
# IAST: watches the running application from the inside. The Java agent of Datadog (Apache-2.0)
# follows the input of every request through the code and reports where it reaches SQL, a file, a
# command and so on, even when the request itself is harmless. No account, no secret: the agent sends
# its findings to a receiver next to it (.github/iast/Dockerfile), in a network without a way out.
#
# Starts the production image with a Postgres (compose.yaml), but with the jar of `iastProbeJar`:
# the application plus routes that are vulnerable on purpose (src/iast). Calls every operation of the API
# description once, then the vulnerable routes. .github/iast-findings.sh judges the result: it fails on
# a finding that .github/iast-accepted.tsv does not accept, on an operation that was not
# called, and on a vulnerable route that the agent did not report.
#
# Needs Docker, jq, the jars (./gradlew bootJar iastFiles) and the API description (./gradlew test).
# Results: build/iast/ (traces.json, app.log).
set -euo pipefail
cd "$(dirname "$0")/.."

out=build/iast
for f in build/libs/notes.jar "$out/probe.jar" "$out/dd-java-agent.jar" build/openapi/openapi.json; do
  [ -f "$f" ] || { echo "iast: $f is missing (./gradlew bootJar iastFiles test)" >&2; exit 1; }
done
rm -f "$out/traces.json" "$out/app.log"

# FULL: every request, every finding, no sampling and no limit per request. More memory than in
# production, because the agent needs some.
cat > "$out/compose.override.yaml" <<YAML
services:
  receiver:
    build: $PWD/.github/iast
  app:
    ports: !reset []
    mem_limit: 1g
    depends_on:
      receiver:
        condition: service_started
    environment:
      JAVA_TOOL_OPTIONS: -javaagent:/iast/dd-java-agent.jar
      # The agent does not know Jackson 3 (see build.gradle).
      SPRING_HTTP_CONVERTERS_PREFERRED_JSON_MAPPER: jackson2
      DD_IAST_ENABLED: "true"
      DD_IAST_DETECTION_MODE: FULL
      DD_AGENT_HOST: receiver
      DD_REMOTE_CONFIG_ENABLED: "false"
      DD_INSTRUMENTATION_TELEMETRY_ENABLED: "false"
    volumes:
      - $PWD/$out/dd-java-agent.jar:/iast/dd-java-agent.jar:ro
      - $PWD/$out/probe.jar:/app/app.jar:ro
networks:
  default:
    internal: true
YAML
compose=(docker compose -p iast -f compose.yaml -f "$out/compose.override.yaml")
cleanup() {
  "${compose[@]}" logs app > "$out/app.log" 2>&1 || true
  "${compose[@]}" down -v > /dev/null 2>&1 || true
}
trap cleanup EXIT
"${compose[@]}" up -d --build --quiet-pull 2>&1 | tail -n 20

# X-Forwarded-Proto as Fly sends it, so that the application behaves as behind HTTPS.
in_network() { "${compose[@]}" exec -T receiver curl -sS --max-time 20 -H 'X-Forwarded-Proto: https' "$@"; }

echo "iast: waiting for the application"
for _ in $(seq 60); do
  in_network -f -o /dev/null http://app:8080/actuator/health 2> /dev/null && break
  sleep 1
done
in_network -f -o /dev/null http://app:8080/actuator/health

# Login of compose.yaml and the CSRF token, as in dast.sh. A request that fails stops the scan.
calls=0
call() { # method, path, JSON body (optional)
  local body=()
  [ -z "${3:-}" ] || body=(-H 'Content-Type: application/json' -d "$3")
  echo "iast: $1 $2" >&2
  in_network -f -X "$1" -u dev:dev -H 'Cookie: XSRF-TOKEN=iast' -H 'X-XSRF-TOKEN: iast' "${body[@]}" "http://app:8080$2"
  calls=$((calls + 1))
}

# Every operation of the API. A new one is added here; until then iast-findings.sh fails.
call POST /api/notes '{"text":"iast"}' > "$out/note.json"
id=$(jq -r .id "$out/note.json")
{
  call GET /api/notes
  call GET /api/notes/count
  call POST "/api/notes/$id/reminders" '{"dueAt":"2099-01-01T00:00:00Z"}'
  call GET /api/reminders
  call DELETE "/api/notes/$id"
  call GET /
  # The self-test: the routes of src/iast.
  call GET '/iast-probe/query?text=iast'
  call GET /iast-probe/path/iast
  call POST /iast-probe/body '{"text":"iast"}'
} > /dev/null

# The agent sends its traces about once a second.
for _ in $(seq 30); do
  in_network http://localhost:8126/test/traces > "$out/traces.json"
  seen=$(jq '[.[][] | select(.metrics["_dd.iast.enabled"] == 1 and .meta["http.route"] != "/actuator/health")] | length' "$out/traces.json")
  [ "$seen" -lt "$calls" ] || break
  sleep 1
done

.github/iast-findings.sh "$out/traces.json" build/openapi/openapi.json .github/iast-accepted.tsv

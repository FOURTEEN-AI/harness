#!/usr/bin/env bash
# Test of .github/iast-findings.sh, which judges the IAST scan, with made-up traces: a complete scan
# passes; a finding that is not accepted, an agent that misses a vulnerable route and an operation
# that was not called fail. Needs jq, no Docker.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
failed=0

echo '{"paths":{"/api/notes":{"get":{},"post":{}},"/api/notes/{id}":{"delete":{}}}}' > "$T/openapi.json"
printf '# reason\nNO_HTTPONLY_COOKIE\tXSRF-TOKEN\tcomment\n' > "$T/accepted.tsv"

# span METHOD ROUTE STATUS [FINDING...]: one trace with one span, findings as JSON objects
span() {
  local method=$1 route=$2 status=$3
  shift 3
  jq -cn --arg m "$method" --arg r "$route" --arg s "$status" '$ARGS.positional as $v
    | [{resource: "\($m) \($r)", metrics: {"_dd.iast.enabled": 1},
        meta: ({"http.method": $m, "http.route": $r, "http.status_code": $s}
          + if $v == [] then {} else {"_dd.iast.json": ({vulnerabilities: $v} | tojson)} end)}]' \
    --jsonargs "$@"
}
sql() { # class
  jq -cn --arg c "$1" '{type: "SQL_INJECTION", evidence: {valueParts: [{value: "select "}]}, location: {path: $c, method: "select"}}'
}
cookie() { # name
  jq -cn --arg n "$1" '{type: "NO_HTTPONLY_COOKIE", evidence: {value: $n}, location: {path: "x.Response", method: "addCookie"}}'
}
probe=de.fourteen.notes.iastprobe.IastProbeController
probes() {
  span GET /iast-probe/query 200 "$(sql "$probe")"
  span GET '/iast-probe/path/{text}' 200 "$(sql "$probe")"
  span POST /iast-probe/body 200 "$(sql "$probe")"
}
operations() {
  span GET /api/notes 200 "$(cookie XSRF-TOKEN)"
  span POST /api/notes 201
  span DELETE '/api/notes/{id}' 204
}
# expect NAME CODE TEXT: judges the traces on stdin, compares the exit code and the output
expect() {
  local code
  jq -s . > "$T/traces.json"
  "$root/.github/iast-findings.sh" "$T/traces.json" "$T/openapi.json" "$T/accepted.tsv" > "$T/out" 2>&1
  code=$?
  if [ "$code" -eq "$2" ] && grep -qF -- "$3" "$T/out"; then echo "ok   $1"
  else echo "FAIL $1 (exit $code)"; cat "$T/out"; failed=1; fi
}

{ probes; operations; } | expect "a complete scan with an accepted finding passes" 0 "accepted: NO_HTTPONLY_COOKIE, XSRF-TOKEN"
{ probes; operations; span GET / 200 "$(sql de.fourteen.notes.Real)"; } \
  | expect "a finding in the application fails" 1 "FAIL SQL_INJECTION, de.fourteen.notes.Real#select"
{ probes; operations; span GET / 200 "$(cookie SESSION)"; } \
  | expect "an accepted type with another detail fails" 1 "FAIL NO_HTTPONLY_COOKIE, SESSION"
{ probes | sed '$d'; span POST /iast-probe/body 200; operations; } \
  | expect "a vulnerable route without a report fails" 1 "FAIL the agent does not report the SQL injection of POST /iast-probe/body"
{ probes; operations | sed '$d'; } \
  | expect "an operation that was not called fails" 1 "FAIL not called with success: DELETE /api/notes/{id}"
{ probes; operations | sed '$d'; span DELETE '/api/notes/{id}' 403; } \
  | expect "an operation that was refused fails" 1 "FAIL not called with success: DELETE /api/notes/{id}"
: | expect "no traces at all fail" 1 "FAIL the agent does not report"
exit "$failed"

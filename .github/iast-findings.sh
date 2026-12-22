#!/usr/bin/env bash
# Judges the traces of the IAST scan (.github/iast.sh). Fails when
#   - the agent did not report the SQL injection of a vulnerable route (src/iast): it is blind there;
#   - an operation of the API description was not called with success under the agent;
#   - there is a finding that the list of accepted findings does not name.
# A finding is named by its type and its detail: the evidence (for example the name of the cookie) or,
# without a plain one, the class and the method.
# Usage: iast-findings.sh <traces.json> <openapi.json> <accepted.tsv>
set -euo pipefail
traces=$1 openapi=$2 accepted=$3
failed=0
problem() { echo "FAIL $1"; failed=1; }

# One line per request that the agent watched: method and route, status.
requests=$(jq -r '.[][] | select(.metrics["_dd.iast.enabled"] == 1 and .meta["http.route"] != null)
  | "\(.meta["http.method"]) \(.meta["http.route"])\t\(.meta["http.status_code"])"' "$traces" | sort -u)
# One line per finding: type, detail, class, request (or the name of the span).
findings=$(jq -r '.[][] | . as $span | .meta["_dd.iast.json"] // empty | fromjson | .vulnerabilities[]
  | [.type, (.evidence.value // "\(.location.path)#\(.location.method)"), .location.path,
     (if $span.meta["http.route"] then "\($span.meta["http.method"]) \($span.meta["http.route"])" else $span.resource end)]
  | @tsv' "$traces" | sort -u)

probe=de.fourteen.notes.iastprobe.IastProbeController
for route in 'GET /iast-probe/query' 'GET /iast-probe/path/{text}' 'POST /iast-probe/body'; do
  if awk -F'\t' -v p="$probe" -v r="$route" '$1 == "SQL_INJECTION" && $3 == p && $4 == r { f = 1 } END { exit !f }' <<< "$findings"; then
    echo "ok   the agent reports the SQL injection of $route"
  else
    problem "the agent does not report the SQL injection of $route: it does not see this input"
  fi
done

while IFS= read -r operation; do
  if awk -F'\t' -v o="$operation" '$1 == o && $2 ~ /^2/ { f = 1 } END { exit !f }' <<< "$requests"; then
    echo "ok   called: $operation"
  else
    problem "not called with success: $operation (add it to .github/iast.sh)"
  fi
done < <(jq -r '.paths | to_entries[] | .key as $path | .value | keys[]
  | select(IN("get", "put", "post", "delete", "patch")) | "\(ascii_upcase) \($path)"' "$openapi")

while IFS=$'\t' read -r type detail class request; do
  [ -n "$type" ] && [ "$class" != "$probe" ] || continue
  if awk -F'\t' -v t="$type" -v d="$detail" '!/^#/ && $1 == t && $2 == d && $3 != "" { f = 1 } END { exit !f }' "$accepted"; then
    echo "accepted: $type, $detail ($request)"
  else
    problem "$type, $detail, in $class ($request)"
  fi
done <<< "$findings"
exit "$failed"

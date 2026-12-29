#!/usr/bin/env bash
# Test of .github/fossa-issues.sh with a stub for curl (no network, no FOSSA): each category is
# judged alone, and no reliable answer never passes. Needs jq.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir "$T/bin"

# Answers with the file of the category; no file: the request fails like curl -f.
cat > "$T/bin/curl" <<'S'
#!/usr/bin/env bash
for a in "$@"; do case "$a" in category=*) cat "$STUB/${a#category=}.json" 2> /dev/null || exit 22 ;; esac; done
S
chmod +x "$T/bin/curl"

none='{"issues":[]}'
licence='{"issues":[{"id":1,"type":"policy_flag","license":"EPL-2.0","source":{"name":"a:lib","version":"1.0"}}]}'
cve='{"issues":[{"id":2,"type":"vulnerability","severity":"high","cve":"CVE-2026-1","source":{"id":"mvn+b:lib$2.0","name":"The B Library","version":"2.0"},"remediation":{"completeFix":"2.1"}}]}'
bare='{"issues":[{"id":3}]}'

answers() { # licensing vulnerability quality
  rm -rf "$T/stub"; mkdir "$T/stub"
  printf '%s' "$1" > "$T/stub/licensing.json"
  printf '%s' "$2" > "$T/stub/vulnerability.json"
  printf '%s' "$3" > "$T/stub/quality.json"
}
failed=0
expect() { # name, exit status, text of the output or "", outcome of fossa test, category...
  local name=$1 want=$2 text=$3 outcome=$4 got
  shift 4
  PATH="$T/bin:$PATH" STUB="$T/stub" FOSSA_API_TOKEN=x REVISION=abc TEST_OUTCOME="$outcome" \
    "$root/.github/fossa-issues.sh" "$@" > "$T/out" 2>&1
  got=$?
  # Without a text the output must be empty.
  if [ "$got" -eq "$want" ] && if [ -n "$text" ]; then grep -qF -- "$text" "$T/out"; else [ ! -s "$T/out" ]; fi; then echo "ok   $name"
  else echo "FAIL $name (exit $got)"; cat "$T/out"; failed=1; fi
}

answers "$none" "$none" "$none"
expect "no issue passes" 0 "" success licensing
expect "a failed test without an issue is an error" 2 "fossa test failed" failure licensing
expect "an analysis that did not finish is an error" 2 "did not finish" "" licensing
expect "a skipped test is an error" 2 "did not finish" skipped vulnerability quality
expect "an unknown category is an error" 2 "unknown category" success security

answers "$none" "$cve" "$none"
expect "a vulnerability does not fail the licences" 0 "" failure licensing
expect "a vulnerability is listed with its fix" 1 '- HIGH CVE-2026-1: `b:lib` 2.0, fixed in 2.1' failure vulnerability quality
expect "an issue fails even when the test passed" 1 "CVE-2026-1" success vulnerability

answers "$licence" "$none" "$none"
expect "a licence does not fail the vulnerabilities" 0 "" failure vulnerability quality
expect "a licence is listed" 1 '- POLICY_FLAG EPL-2.0: `a:lib` 1.0' failure licensing

answers "$none" "$none" "$bare"
expect "an issue without the known fields still fails" 1 "issue 3" failure vulnerability quality

answers "$none" '{"error":"x"}' "$none"
expect "an answer without a list is an error" 2 "no list of issues" success vulnerability
answers "$none" "$none" "$none"; rm "$T/stub/quality.json"
expect "a request that fails is an error" 2 "no answer" success licensing

exit $failed

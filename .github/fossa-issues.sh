#!/usr/bin/env bash
# Prints the active issues of FOSSA for one revision of this project as a Markdown list, by category:
# `fossa test` cannot tell licences from vulnerabilities, the API can.
#   fossa-issues.sh <category>...   licensing, vulnerability, quality
# Run it after the analysis was uploaded and `fossa test` has waited for the issues.
# TEST_OUTCOME is the outcome of that test (success or failure). A failed test with no issue in any
# category is an error: the scan did not finish, and no issue would be a false pass.
# Needs FOSSA_API_TOKEN (CI passes the secret FOSSA_API_KEY), curl and jq. REVISION is the commit of the
# scan (default: the HEAD commit), FOSSA_PROJECT the project locator (default: this repository).
# Exit 0: no issue in the given categories. 1: issues. 2: no reliable answer.
# Test: .github/fossa-issues.test.sh.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2
fail() { echo "fossa-issues: $1" >&2; exit 2; }

[ $# -gt 0 ] || fail "usage: fossa-issues.sh licensing|vulnerability|quality..."
for category in "$@"; do
  case "$category" in licensing | vulnerability | quality) ;; *) fail "unknown category $category" ;; esac
done
[ -n "${FOSSA_API_TOKEN:-}" ] || fail "FOSSA_API_TOKEN is not set"
case "${TEST_OUTCOME:-}" in success | failure) ;; *) fail "the analysis did not finish (TEST_OUTCOME is '${TEST_OUTCOME:-}')" ;; esac
revision="${REVISION:-$(git rev-parse HEAD)}"
project="${FOSSA_PROJECT:-custom+65669/github.com/FOURTEEN-AI/harness}"

declare -A issues
total=0
for category in licensing vulnerability quality; do
  answer=$(curl -fsS -g -G https://app.fossa.com/api/v2/issues \
    -H "Authorization: Bearer $FOSSA_API_TOKEN" -H "accept: application/json" \
    --data-urlencode "category=$category" --data-urlencode "status=active" --data-urlencode "count=500" \
    --data-urlencode "scope[type]=project" --data-urlencode "scope[id]=$project" \
    --data-urlencode "scope[revision]=$revision") || fail "FOSSA gives no answer for $category"
  count=$(jq -er '.issues | arrays | length' <<< "$answer") || fail "the answer for $category has no list of issues"
  issues[$category]=$answer
  total=$((total + count))
done
if [ "$TEST_OUTCOME" = failure ] && [ "$total" -eq 0 ]; then
  fail "fossa test failed, but FOSSA has no active issue for $revision: see the log of the test"
fi

found=0
for category in "$@"; do
  # An unknown or missing field never hides an issue: the line then says less. The id of a source is
  # "mvn+group:artifact$version"; its name can be a title ("Apache Commons Lang").
  lines=$(jq -r 'def package: if .id then (.id | sub("^[a-z]+\\+"; "") | sub("\\$[^$]*$"; "")) else .name // "unknown package" end;
    .issues[]
    | "- \(.severity // .type // "issue" | ascii_upcase) \(.cve // .license // .title // "issue \(.id)"): "
      + "`\(.source | package)` \(.source.version // "")"
      + (if .remediation.completeFix then ", fixed in \(.remediation.completeFix)"
         elif .remediation.partialFix then ", partly fixed in \(.remediation.partialFix)" else "" end)' \
    <<< "${issues[$category]}" | sort -u) || fail "the issues of $category cannot be read"
  [ -n "$lines" ] || continue
  found=1
  printf '%s\n' "$lines"
done
exit "$found"

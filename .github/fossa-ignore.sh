#!/usr/bin/env bash
# Ignores in FOSSA the licence findings that .github/fossa-accepted.tsv lists (package@version,
# licence, reason), for one revision of this project. Run it after the analysis was uploaded and
# before `fossa test`. Anything not listed stays active and fails the scan.
#   fossa-ignore.sh            ignore the accepted findings
#   fossa-ignore.sh --dry-run  only print what it would ignore
# Needs FOSSA_API_TOKEN (a token with full access; CI passes the secret FOSSA_API_KEY) and REVISION
# (the commit of the scan, default: the HEAD commit). Needs curl and jq.
# FOSSA_PROJECT is the project locator (default: this repository).
# The field names of an issue are not in the FOSSA docs, so the match is on the whole issue as
# text. A new version of a listed package with the same licence is ignored too (the list says what
# was accepted, and for which version first); a new licence stays active and fails the scan.
# ACCEPTED overrides the list (for the test).
set -euo pipefail
cd "$(dirname "$0")/.."

dry=false
[ "${1:-}" != "--dry-run" ] || dry=true
: "${FOSSA_API_TOKEN:?FOSSA_API_TOKEN is not set}"
revision="${REVISION:-$(git rev-parse HEAD)}"
project="${FOSSA_PROJECT:-custom+65669/github.com/FOURTEEN-AI/harness}"
api="https://app.fossa.com/api/v2/issues"
scope=(--data-urlencode "category=licensing"
  --data-urlencode "scope[type]=project"
  --data-urlencode "scope[id]=$project"
  --data-urlencode "scope[revision]=$revision")
enc() { jq -rn --arg s "$1" '$s|@uri'; }
auth=(-H "Authorization: Bearer $FOSSA_API_TOKEN" -H "accept: application/json")

echo "project: $project, revision: $revision"
issues="$(curl -fsS -g -G "$api" "${auth[@]}" "${scope[@]}" \
  --data-urlencode "status=active" --data-urlencode "count=500")"
echo "active licence issues: $(jq '.issues | length' <<< "$issues")"

accepted=0
list="${ACCEPTED:-.github/fossa-accepted.tsv}"
while IFS=$'\t' read -r package licence reason; do
  case "$package" in "" | \#*) continue ;; esac
  # An issue is accepted when its text names the package and the licence, whatever the version:
  # a new version of an accepted package with the same licence is carried over, a new licence is
  # not. Package and licence must not continue with a name character (tomcat-embed-core is not
  # tomcat-embed-core-x, EPL-2.0 is not EPL-2.0-or-later).
  mapfile -t ids < <(jq -r --arg p "${package%@*}" --arg l "$licence" \
    'def lit: gsub("(?<c>[^A-Za-z0-9_-])"; "\\" + .c);
     .issues[] | tojson as $t
     | select(($t | test("(^|[^A-Za-z0-9_.-])" + ($p | lit) + "([^A-Za-z0-9_-]|$)"))
       and ($t | test("(^|[^A-Za-z0-9])" + ($l | lit) + "([^A-Za-z0-9_.+-]|$)"))) | .id' \
    <<< "$issues")
  if [ ${#ids[@]} -eq 0 ]; then
    echo "not active (nothing to do): $package $licence"
    continue
  fi
  version_note=""
  jq -e --arg v "${package##*@}" '[.issues[] | tojson | contains($v)] | any' <<< "$issues" > /dev/null \
    || version_note=" (a version other than ${package##*@}, carried over)"
  echo "ignore ${#ids[@]} issue(s): $package $licence$version_note"
  accepted=$((accepted + ${#ids[@]}))
  $dry && continue
  url="$api?category=licensing&scope[type]=project&scope[id]=$(enc "$project")&scope[revision]=$(enc "$revision")"
  for i in "${!ids[@]}"; do url+="&ids[$i]=$(enc "${ids[$i]}")"; done
  body="$(jq -n --arg n "$package, $licence: $reason" '{type: "ignore", reason: "other", notes: $n}')"
  curl -fsS -g -X PUT "$url" "${auth[@]}" -H "Content-Type: application/json" --data "$body"
  echo
done < "$list"

echo "ignored: $accepted"

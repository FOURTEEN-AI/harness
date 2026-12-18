#!/usr/bin/env bash
# Ignores in FOSSA the licence findings that .github/fossa-accepted.tsv lists (package@version,
# licence, reason), for one revision of this project. Run it after the analysis was uploaded and
# before `fossa test`. Anything not listed stays active and fails the scan.
#   fossa-ignore.sh            ignore the accepted findings
#   fossa-ignore.sh --dry-run  only print what it would ignore
# Needs FOSSA_API_TOKEN (a token with full access; CI passes the secret FOSSA_API_KEY) and REVISION
# (the commit of the scan, default: the HEAD commit). Needs curl and jq.
# FOSSA_PROJECT is the project locator (default: this repository).
# NOT TESTED against a live account: the field names of an issue are not in the FOSSA docs, so the
# match is on the whole issue as text. Run with --dry-run first.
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
while IFS=$'\t' read -r package licence reason; do
  case "$package" in "" | \#*) continue ;; esac
  # An issue is accepted when its text names the package, its version and the licence.
  mapfile -t ids < <(jq -r --arg p "${package%@*}" --arg v "${package##*@}" --arg l "$licence" \
    '.issues[] | select((tojson | contains($p)) and (tojson | contains($v)) and (tojson | contains($l))) | .id' \
    <<< "$issues")
  if [ ${#ids[@]} -eq 0 ]; then
    echo "not active (nothing to do): $package $licence"
    continue
  fi
  echo "ignore ${#ids[@]} issue(s): $package $licence"
  accepted=$((accepted + ${#ids[@]}))
  $dry && continue
  url="$api?category=licensing&scope[type]=project&scope[id]=$(enc "$project")&scope[revision]=$(enc "$revision")"
  for i in "${!ids[@]}"; do url+="&ids[$i]=$(enc "${ids[$i]}")"; done
  body="$(jq -n --arg n "$package, $licence: $reason" '{type: "ignore", reason: "other", notes: $n}')"
  curl -fsS -g -X PUT "$url" "${auth[@]}" -H "Content-Type: application/json" --data "$body"
  echo
done < .github/fossa-accepted.tsv

echo "ignored: $accepted"

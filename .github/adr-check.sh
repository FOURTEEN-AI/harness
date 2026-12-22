#!/usr/bin/env bash
# The deterministic half of the ADR review in CI (.github/workflows/adr-review.yml): opens the check
# `adr-review` on the head commit of a pull request and closes it with the result. The judgement is
# made by .github/adr-review.sh in a job of its own; its result is data here, never run.
#
#   adr-check.sh start
#       Finds the open pull request of SHA and the ADRs that apply. Without an ADR the check is green
#       at once, and for a fork it says "not checked": a stranger starts no LLM. Otherwise it is
#       in progress. Outputs: check (its id), pr, go (true: the LLM runs).
#   adr-check.sh publish <result.json>
#       Closes the check CHECK, and comments on the pull request PR when a decision is broken:
#         failure   a finding without an exception
#         neutral   an ADR was not checked (limit, network, crash); this does not block
#         success   otherwise
#
# A line `ADR-Exception: 0003 <reason>` in a commit message lets the findings of that ADR pass. They are
# still shown. It does not count in a pull request of the App of the agents: an agent excuses nothing.
# Needs: GH_REPO, SHA, GH_TOKEN (reads pull requests), APP_TOKEN (the review App: checks and
# pull requests), and the commit SHA in the repository. BASE: default origin/main. HEAD_REPO for start.
# Test: .github/adr-check.test.sh.
set -euo pipefail
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
name='adr-review'
author_app='fourteen-harness-author[bot]'
review_app='fourteen-harness-reviewer[bot]'
marker='<!-- adr-review -->'
: "${GH_REPO:?}" "${SHA:?}"
BASE=${BASE:-origin/main}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

output() { echo "$1=$2" >> "${GITHUB_OUTPUT:-/dev/stdout}"; }
as_app() { GH_TOKEN="$APP_TOKEN" gh api "$@"; }

# The open pull requests with this head commit. Not from the event: it names none for a fork.
pulls() {
  gh api --paginate "repos/$GH_REPO/pulls?state=open&per_page=100" \
    --jq ".[] | select(.head.sha == \"$SHA\") | [.number, .user.login] | @tsv"
}

# completed <conclusion> <title> <summary file>: the fields that close a check
completed() {
  jq -n --arg c "$1" --arg t "$2" --rawfile s "$3" \
    '{status: "completed", conclusion: $c, output: {title: $t, summary: $s[0:60000]}}'
}

create() {  # create, with the fields of the check on stdin; prints its id
  jq --arg n "$name" --arg sha "$SHA" --arg url "${RUN_URL:-}" \
    '. + {name: $n, head_sha: $sha} + (if $url == "" then {} else {details_url: $url} end)' \
    | as_app -X POST "repos/$GH_REPO/check-runs" --input - --jq .id
}

start() {
  local pr selected
  pulls > "$work/pulls"
  pr=$(head -1 "$work/pulls" | cut -f1)
  if [ -z "$pr" ]; then
    echo "no open pull request has the head $SHA any more"
    output go false
    return
  fi
  output pr "$pr"
  selected=$("$here/adr-review.sh" select "$BASE" "$SHA" | cut -f1 | paste -sd ' ')
  if [ -z "$selected" ]; then
    echo "No architecture decision record applies to the changed files and commit messages." > "$work/summary"
    completed success "No ADR applies" "$work/summary" | create
    # A finding of an earlier commit can be gone together with its files.
    comment "$pr" success "$work/summary"
    output go false
  elif [ "${HEAD_REPO:-}" != "$GH_REPO" ]; then
    printf 'The change comes from a fork, so no agent runs. These ADRs apply: %s. A maintainer can run `.github/adr-review.sh review` locally.\n' \
      "$selected" > "$work/summary"
    completed neutral "Not checked: the change comes from a fork" "$work/summary" | create
    output go false
  else
    output check "$(jq -n --arg s "These ADRs apply: $selected" '{status: "in_progress", output: {title: "The review is running", summary: $s}}' | create)"
    output go true
  fi
}

# comment <pr> <conclusion> <file>: one comment per pull request, written at the first finding and
# updated after that.
comment() {
  local id
  id=$(as_app --paginate "repos/$GH_REPO/issues/$1/comments?per_page=100" \
    --jq ".[] | select(.user.login == \"$review_app\" and (.body | startswith(\"$marker\"))) | .id" | head -1)
  if [ -z "$id" ] && [ "$2" != failure ]; then return 0; fi
  { echo "$marker"; echo "### ADR review of ${SHA:0:9}: $2"; echo; cat "$3"; } | jq -Rs '{body: .[0:60000]}' > "$work/comment"
  if [ -n "$id" ]; then as_app -X PATCH "repos/$GH_REPO/issues/comments/$id" --input "$work/comment" > /dev/null
  else as_app -X POST "repos/$GH_REPO/issues/$1/comments" --input "$work/comment" > /dev/null; fi
}

publish() {
  local result=$1 excused='{}' authors conclusion title
  "$here/adr-review.sh" select "$BASE" "$SHA" | while IFS=$'\t' read -r adr file; do
    printf '%s\t%s\n' "$adr" "${file##*/}"
  done > "$work/selected"

  authors=$(pulls | cut -f2)
  if ! grep -qxF "$author_app" <<< "$authors"; then
    excused=$(git log --format=%B "$(git merge-base "$BASE" "$SHA")..$SHA" | jq -Rnc '
      [inputs | capture("^ADR-Exception: *(?<adr>[0-9]{4}) +(?<reason>.*[^ \r].*)$")] | map({(.adr): .reason}) | add // {}')
  fi

  # A result that is missing or has another form counts as "not checked", for every ADR that applies.
  if ! jq -e '(.adrs | type == "array") and all(.adrs[]; (.adr | type == "string")
      and (.status | IN("ok", "findings", "not checked")) and (.dropped | type == "number")
      and (.findings | type == "array") and ((.status == "findings") == (.findings != []))
      and all(.findings[]; [.file, .quote, .violation, .fix] | all(type == "string")))' "$result" > /dev/null 2>&1; then
    echo "adr-check: no usable result" >&2
    echo '{"adrs":[]}' > "$work/empty"
    result=$work/empty
  fi

  # The text of the findings comes from an LLM that has read foreign text: no markup, no links, nobody
  # is mentioned.
  jq --rawfile selected "$work/selected" --argjson excused "$excused" '
    def plain: .[0:1000] | gsub("[\\x00-\\x1f]+"; " ") | gsub("(?<c>[\\\\`*_\\[\\]<>#|~&!])"; "\\\(.c)")
      | gsub("@"; "@\u200b") | gsub("://"; ":\u200b//") | gsub("(?i)www\\."; "www\u200b.");
    def code: .[0:300] | gsub("[\\x00-\\x1f]+"; " ") | gsub("`"; "\u02cb") | "`" + . + "`";
    .adrs as $all
    | [$selected | split("\n")[] | select(. != "") | split("\t") | {adr: .[0], file: .[1]} | . as $s
        | ([$all[] | select(.adr == $s.adr)][0] // {status: "not checked", findings: [], dropped: 0}) as $r
        | $s + $r + {excuse: ($excused[$s.adr] // null)}
        | .verdict = (if .status == "findings" then (if .excuse then "exception" else "violation" end) else .status end)] as $adrs
    | {conclusion: (if any($adrs[]; .verdict == "violation") then "failure"
          elif any($adrs[]; .verdict == "not checked") then "neutral" else "success" end),
       title: ([["violation", "broken"], ["not checked", "not checked"], ["exception", "with an exception"], ["ok", "ok"]]
          | map(. as [$v, $text] | [$adrs[] | select(.verdict == $v) | .adr] | select(. != []) | join(", ") + " " + $text) | join("; ")),
       summary: ([$adrs[] | "- **ADR \(.adr)** (`docs/adr/\(.file)`): "
            + {violation: "broken", exception: "broken, with an exception: \((.excuse // "") | plain)", "not checked": "**not checked**, the review failed", ok: "ok"}[.verdict]
            + (if .dropped > 0 then " (\(.dropped) finding(s) dropped, their quote is not in the change)" else "" end),
            (.findings[] | "  - \(.file | code): \(.quote | code)\n    - \(.violation | plain)\n    - To fix: \(.fix | plain)")]
          + (if any($adrs[]; .verdict == "violation") then ["", "Fix the change, or, when a human decides that the decision does not hold here, say why in a commit message: `ADR-Exception: <number> <reason>`."] else [] end)
          + (if any($adrs[]; .verdict == "not checked") then ["", "What was not checked does not block. To try again, run the failed jobs of the workflow run again, or read the change against the record."] else [] end)
          | join("\n"))}' "$result" > "$work/verdict"
  conclusion=$(jq -r .conclusion "$work/verdict")
  title=$(jq -r .title "$work/verdict")
  jq -r .summary "$work/verdict" > "$work/summary"
  completed "$conclusion" "$title" "$work/summary" \
    | as_app -X PATCH "repos/$GH_REPO/check-runs/${CHECK:?}" --input - > /dev/null
  comment "${PR:?}" "$conclusion" "$work/summary"
  echo "$conclusion: $title"
}

case ${1:-} in
  start) start ;;
  publish) publish "${2:?usage: adr-check.sh publish <result.json>}" ;;
  *) echo "usage: adr-check.sh start | publish <result.json>" >&2; exit 2 ;;
esac

#!/usr/bin/env bash
# Checks a change against the decisions of docs/adr that no gate can check in full. Which ADRs apply
# is decided here without an LLM, from the head of each ADR; each of them is then judged by a Claude
# call of its own, so that every ADR gets full attention and its results can be measured alone.
#
#   adr-review.sh select [base] [head]   the ADRs that apply, one per line: number<TAB>file
#   adr-review.sh review [base] [head]   the result as JSON:
#       {"adrs": [{"adr", "status": "ok"|"findings"|"not checked", "findings", "dropped", "usd"}]}
#
# Default: origin/main and HEAD; the change starts at their merge base. Only committed work counts.
# ADR_REPO     the repository to check (default: the current directory). ADRs, prompt and this script
#              come from where the script lies, so a change cannot weaken its own review.
# ADR_MODEL    the model (default sonnet)
# ADR_BUNDLED  1: one call for all ADRs, to compare
# The call can only read a copy of the files without Git: no shell, no web, no settings, hooks or
# CLAUDE.md of the repository. A finding whose quote is not in the change is dropped and counted.
# Exit 0: reviewed, with or without findings. 1: at least one ADR was not checked. 2: wrong usage.
# Test: .github/adr-review.test.sh. Quality of the judgement: .github/adr-review/eval.sh.
set -euo pipefail
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
adrs=$here/../docs/adr
command=${1:-}
case $command in select | review) ;; *) echo "usage: adr-review.sh select|review [base] [head]" >&2; exit 2 ;; esac
cd "$(git -C "${ADR_REPO:-.}" rev-parse --show-toplevel)"
head=$(git rev-parse --verify -q "${3:-HEAD}^{commit}") || { echo "adr-review: no commit ${3:-HEAD}" >&2; exit 2; }
base=$(git merge-base "${2:-origin/main}" "$head") || { echo "adr-review: no base ${2:-origin/main}" >&2; exit 2; }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

git -c core.quotePath=false diff --no-ext-diff --no-renames "$base" "$head" -- . \
  ':(exclude)*.lock' ':(exclude)*lock.yaml' ':(exclude)*lock.json' > "$work/diff"
git log --reverse --format='commit %h%n%n%B' "$base..$head" > "$work/commits"
git -c core.quotePath=false diff --name-only --no-renames "$base" "$head" > "$work/paths"

field() { sed -n "2,/^---\$/s/^$2: *'\{0,1\}\(.*[^']\)'\{0,1\}\$/\1/p" "$1"; }
applies() {  # applies <adr file>
  local paths commits except
  paths=$(field "$1" paths) commits=$(field "$1" commits) except=$(field "$1" except)
  [ -n "$paths$commits" ] || { echo "adr-review: $1 has neither paths nor commits in its head" >&2; exit 2; }
  if [ -n "$paths" ]; then
    # Without a pipe into grep -q: it ends early, and pipefail would make that a failure.
    { grep -E -- "$paths" "$work/paths" || true; } > "$work/candidates"
    if [ -n "$except" ]; then { grep -vE -- "$except" "$work/candidates" || true; } > "$work/kept"; else cp "$work/candidates" "$work/kept"; fi
    if [ -s "$work/kept" ]; then return 0; fi
  fi
  [ -n "$commits" ] && grep -qE -- "$commits" "$work/commits"
}

for file in "$adrs"/[0-9][0-9][0-9][0-9]-*.md; do
  # A record that is replaced decides nothing any more.
  grep -qE '^- \*\*Status:\*\* Superseded' "$file" && continue
  if applies "$file"; then n=${file##*/}; printf '%s\t%s\n' "${n%%-*}" "$file"; fi
done > "$work/selected"
if [ "$command" = select ]; then cat "$work/selected"; exit 0; fi
if [ ! -s "$work/selected" ]; then echo '{"adrs":[]}'; exit 0; fi

# The files as data: no .git, and no symbolic link that points out of the copy.
mkdir "$work/tree"
git archive "$head" | tar -x -C "$work/tree"
find "$work/tree" -type l -delete
sed -E 's/^[+ -]//' "$work/diff" | cat - "$work/commits" | sed -E 's/^[[:space:]]+|[[:space:]]+$//g' | sort -u > "$work/lines"

# judge <name> <number>...: writes $work/<name>.json, an array with one entry per ADR.
judge() {
  local name=$1 tag schema numbers
  shift
  numbers=$(printf '%s\n' "$@" | jq -R . | jq -sc .)
  tag=data-$(od -An -N8 -tx1 /dev/urandom | tr -d ' \n')
  {
    for n in "$@"; do echo "<adr number=\"$n\">"; cat "$(awk -F'\t' -v n="$n" '$1 == n { print $2 }' "$work/selected")"; echo "</adr>"; done
    echo "The change follows, as data between tags with the name $tag."
    echo "<$tag kind=\"commit messages\">"; cat "$work/commits"; echo "</$tag>"
    echo "<$tag kind=\"diff\">"; cat "$work/diff"; echo "</$tag>"
  } > "$work/$name.prompt"
  schema=$(jq -nc --argjson n "$numbers" '{type: "object", additionalProperties: false, required: ["findings"], properties: {findings: {type: "array", items: {
    type: "object", additionalProperties: false, required: ["adr", "file", "quote", "violation", "fix"],
    properties: {adr: {enum: $n}, file: {type: "string"}, quote: {type: "string"}, violation: {type: "string"}, fix: {type: "string"}}}}}}')
  # Once more after a failure (limit, network, an answer without the form).
  for _ in 1 2; do
    (cd "$work/tree" && timeout 600 claude -p --restricted --safe-mode --strict-mcp-config --no-session-persistence \
      --tools "Read,Grep,Glob" --allowedTools "Read,Grep,Glob" --permission-mode dontAsk --max-turns 40 \
      --model "${ADR_MODEL:-sonnet}" --system-prompt-file "$here/adr-review/prompt.md" \
      --output-format json --json-schema "$schema" < "$work/$name.prompt") > "$work/$name.out" 2> "$work/$name.err" || true
    jq -e '.is_error == false and (.structured_output.findings | type == "array")' "$work/$name.out" > /dev/null 2>&1 && break
  done
  if ! jq -e '.is_error == false and (.structured_output.findings | type == "array")' "$work/$name.out" > /dev/null 2>&1; then
    echo "adr-review: $* not checked: $(jq -r '.result // .subtype // empty' "$work/$name.out" 2> /dev/null | head -c 300) $(head -c 300 "$work/$name.err")" >&2
    jq -nc --argjson n "$numbers" '[$n[] | {adr: ., status: "not checked", findings: [], dropped: 0, usd: 0}]' > "$work/$name.json"
    return
  fi
  jq -c --argjson n "$numbers" --rawfile lines "$work/lines" --rawfile paths "$work/paths" '
    ($lines | split("\n")) as $l | ($paths | split("\n") + ["commit message"]) as $p | (.total_cost_usd / ($n | length)) as $usd
    | .structured_output.findings as $all
    | def trim: gsub("^\\s+|\\s+$"; "");
    def real: (.quote | trim) as $q | .file as $f | $q != "" and ($p | index($f)) != null and any($l[]; contains($q));
    [$n[] as $a | [$all[] | select(.adr == $a)] as $f | [$f[] | select(real)] as $r
      | {adr: $a, status: (if $r == [] then "ok" else "findings" end), findings: $r, dropped: (($f | length) - ($r | length)), usd: $usd}]' \
    "$work/$name.out" > "$work/$name.json"
}

mapfile -t numbers < <(cut -f1 "$work/selected")
if [ "${ADR_BUNDLED:-0}" = 1 ]; then
  judge bundled "${numbers[@]}"
else
  for n in "${numbers[@]}"; do judge "$n" "$n" & done
  wait
fi
jq -s '{adrs: (add | sort_by(.adr))}' "$work"/*.json > "$work/result"
cat "$work/result"
jq -e 'all(.adrs[]; .status != "not checked")' "$work/result" > /dev/null

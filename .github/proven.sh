#!/usr/bin/env bash
# Decides on main whether a pull request has passed the CI on exactly this content already, so that the
# checks do not run a second time (ci.yml, job `proven`). The proof is the Git tree: the tree of the
# commit on main is the one of the head of a merged pull request, and ci.yml was green for that head.
# If main moved in between, the trees differ. The results of the scenarios (jgiven) must still be there,
# because the Pages workflow needs them. Anything else, an error of the API too, means: run everything.
# Output: run=<id of the CI run of the pull request>, or empty. Always exit 0.
# Needs: GH_REPO, GH_TOKEN, SHA, GITHUB_OUTPUT. Test: .github/proven.test.sh.
set -uo pipefail
: "${GH_REPO:?}" "${SHA:?}"

finish() {  # finish <run or empty> <text>
  echo "run=$1" >> "${GITHUB_OUTPUT:-/dev/stdout}"
  echo "$2" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
  exit 0
}
all() { finish "" "Every check runs: $1."; }

tree_of() { gh api "repos/$GH_REPO/git/commits/$1" --jq .tree.sha; }

tree=$(tree_of "$SHA") && [ -n "$tree" ] || all "the commit cannot be read"
pulls=$(gh api "repos/$GH_REPO/commits/$SHA/pulls" \
  --jq '.[] | select(.merged_at != null and .base.ref == "main") | "\(.number) \(.head.sha)"') \
  || all "the pull requests cannot be read"
[ -n "$pulls" ] || all "no merged pull request has this commit"

while read -r number head; do
  [ "$(tree_of "$head")" = "$tree" ] || continue
  run=$(gh api "repos/$GH_REPO/actions/workflows/ci.yml/runs?event=pull_request&status=success&head_sha=$head" \
    --jq '.workflow_runs[0].id // empty') || continue
  [[ $run =~ ^[0-9]+$ ]] || continue
  kept=$(gh api "repos/$GH_REPO/actions/runs/$run/artifacts?per_page=100" \
    --jq '[.artifacts[] | select(.expired | not) | .name | select(. == "jgiven-results" or . == "cucumber-jgiven")] | unique | length')
  [ "$kept" = 2 ] || all "the results of the scenarios of #$number are gone"
  finish "$run" "#$number has passed the checks on the same content: https://github.com/$GH_REPO/actions/runs/$run"
done <<< "$pulls"
all "no pull request has passed the CI on this content"

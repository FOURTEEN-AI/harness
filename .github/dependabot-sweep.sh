#!/usr/bin/env bash
# Looks at every open pull request of Dependabot and decides what happens to it (dependabot-rebase.yml):
#   - red and behind `main`, where a rebase can help: asks Dependabot to rebase
#   - red because of its own update: output `broken`, for the agent (dependency-fix.yml)
#   - green, but nobody merged it: output `ready` ("<number>@<commit>"), for the job `merge`
#   - blocked although nothing runs and nothing failed: a required check is newer than the pull
#     request, asks Dependabot to rebase
# Never merges and never checks out a pull request. Needs: GH_REPO, GH_TOKEN, REBASE_TOKEN (Dependabot
# refuses the command from the GITHUB_TOKEN), GITHUB_OUTPUT. Test: .github/dependabot-sweep.test.sh.
set -euo pipefail
: "${GH_REPO:?}" "${REBASE_TOKEN:?}"
broken="" ready=""

ask_for_rebase() {  # ask_for_rebase <pull request> <why>
  # Asked already, and Dependabot has not pushed since: the last request is newer than the head commit.
  # It gets a day; Dependabot sometimes never reacts, so an older request is made again.
  # One of the GITHUB_TOKEN does not count, Dependabot refused it.
  # shellcheck disable=SC2016 # $asked and $head are jq variables, not shell ones
  if [ "$(gh pr view "$1" --json comments,commits --jq '
    ([.comments[] | select(.body == "@dependabot rebase" and .author.login != "github-actions") | .createdAt] | max // "") as $asked
    | (.commits[-1].committedDate) as $head
    | ($asked != "" and $asked > $head and now - ($asked | fromdate) < 86400)')" = true ]; then
    echo "#$1: $2, asked already, Dependabot has not rebased yet"
    return
  fi
  echo "#$1: $2: asking Dependabot to rebase"
  GH_TOKEN="$REBASE_TOKEN" gh pr comment "$1" --body "@dependabot rebase"
}

not_red() {  # not_red <pull request>
  local pr=$1 sha state running
  sha=$(gh pr view "$pr" --json headRefOid --jq .headRefOid)
  # Also while dependency-updates.yml still waits: it merges the pull request itself.
  running=$(gh run list --commit "$sha" --limit 100 --json status --jq '[.[] | select(.status != "completed")] | length')
  if [ "$running" != 0 ]; then echo "#$pr: not red, $running workflow(s) still running"; return; fi
  # GitHub computes the state only when somebody asks, and says UNKNOWN until then.
  for _ in 1 2 3 4; do
    state=$(gh pr view "$pr" --json mergeStateStatus --jq .mergeStateStatus)
    [ "$state" = UNKNOWN ] || break
    sleep "${SWEEP_PAUSE:-5}"
  done
  case $state in
    CLEAN | UNSTABLE)
      if [ "$(gh pr view "$pr" --json commits --jq '[.commits[].authors[].login] | length > 0 and all(.[]; . == "dependabot[bot]")')" != true ]; then
        echo "#$pr: green, but with commits that are not from Dependabot: a human merges it"
        return
      fi
      echo "#$pr: green and left behind, to be merged"
      ready+=" $pr@$sha"
      ;;
    BLOCKED) ask_for_rebase "$pr" "a required check never ran" ;;
    *) echo "#$pr: not red, state $state, left alone" ;;
  esac
}

red() {  # red <pull request> <branch>
  local pr=$1 branch=$2 behind base runs fixes
  behind=$(gh api "repos/$GH_REPO/compare/main...$branch" --jq .behind_by)
  # Red on a green base: the update itself breaks the build, a rebase changes nothing.
  base=$(gh api "repos/$GH_REPO/compare/main...$branch" --jq .merge_base_commit.sha)
  runs=$(gh run list --workflow ci.yml --branch main --commit "$base" --json status,conclusion)
  if [ "$(jq 'any(.[]; .conclusion == "success")' <<< "$runs")" = true ]; then
    # Only a commit that is not a Dependabot update can have fixed what the update breaks.
    fixes=$(gh api "repos/$GH_REPO/compare/$base...main" \
      --jq '[.commits[] | select(.commit.message | startswith("build(deps") | not)] | length')
    if [ "$fixes" = 0 ]; then
      echo "#$pr: red on a green base ${base:0:7}, and main has no fix since: its own update fails, the agent takes over"
      broken+=" $pr"
      return
    fi
    echo "#$pr: red on a green base ${base:0:7}, but main has $fixes commit(s) that are no update since"
  fi
  if [ "$behind" = 0 ]; then echo "#$pr: red, but not behind main, whose CI is not green"; return; fi
  if [ "$(jq 'any(.[]; .status != "completed")' <<< "$runs")" = true ]; then
    echo "#$pr: the CI of its base ${base:0:7} is still running"
    return
  fi
  ask_for_rebase "$pr" "behind main by $behind, red, base ${base:0:7}"
}

list=$(gh pr list --author 'app/dependabot' --state open --limit 100 --json number,headRefName --jq '.[] | "\(.number) \(.headRefName)"')
while read -r pr branch; do
  [ -n "$pr" ] || continue
  failed=$(gh pr checks "$pr" --required --json bucket \
    --jq '[.[] | select(.bucket == "fail" or .bucket == "cancel")] | length' 2> /dev/null || echo 0)
  if [ "$failed" = 0 ]; then not_red "$pr"; else red "$pr" "$branch"; fi
done <<< "$list"
{ echo "broken=${broken# }"; echo "ready=${ready# }"; } >> "$GITHUB_OUTPUT"

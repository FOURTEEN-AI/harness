#!/usr/bin/env bash
# The required checks of the branch protection of main, the merge method of pull requests (only
# rebase), auto-merge and the Dependabot security updates, from the lists below. A new check is added here,
# in the commit that adds it. Each check counts only from the App that sets it: a workflow of a pull
# request can set a check of any name with its GITHUB_TOKEN. The environments `agent` (the keys of the
# agents), `review` (the key of the App of the review agents, .github/apps/README.md) and `production`
# (Fly, DNS, login, repository settings), only for jobs of main.
# Needs: GH_TOKEN (administration: write), GH_REPO. Prints "changed: ..." per change.
set -euo pipefail
: "${GH_TOKEN:?}" "${GH_REPO:?}"
# The jobs of the workflows (the App GitHub Actions), and the checks of the review App
# fourteen-harness-reviewer (.github/apps/reviewer.json).
actions_app=15368
review_app=6349923
jobs='["analyze (java-kotlin)","analyze (javascript-typescript)","build","commit-messages","dast","harness-integrity","iast","image-scan","license-scan","policy","secret-scan","smells","vulnerability-scan"]'
reviews='["adr-review"]'
checks=$(jq -cn --argjson j "$jobs" --argjson r "$reviews" --argjson a "$actions_app" --argjson b "$review_app" \
  '[($j[] | {context: ., app_id: $a}), ($r[] | {context: ., app_id: $b})] | sort_by(.context)')

current=$(gh api "repos/$GH_REPO/branches/main/protection/required_status_checks")
if [ "$(jq -c '[.checks[] | {context, app_id}] | sort_by(.context)' <<< "$current")" != "$checks" ]; then
  jq -cn --argjson c "$checks" --argjson s "$(jq '.strict' <<< "$current")" '{strict: $s, checks: $c}' \
    | gh api -X PATCH "repos/$GH_REPO/branches/main/protection/required_status_checks" --input - > /dev/null
  echo "changed: required checks of main are now $(jq -r 'map("\(.context) (App \(.app_id))") | join(", ")' <<< "$checks")"
fi
# Pull requests are only rebased: main stays linear, and every commit keeps its message with its
# declarations. Whatever merges a pull request by script needs `gh pr merge --rebase`.
repo=$(gh api "repos/$GH_REPO")
methods=$(jq -c '[.allow_merge_commit, .allow_squash_merge, .allow_rebase_merge]' <<< "$repo")
if [ "$methods" != '[false,false,true]' ]; then
  gh api -X PATCH "repos/$GH_REPO" -F allow_merge_commit=false -F allow_squash_merge=false -F allow_rebase_merge=true > /dev/null
  echo "changed: pull requests can only be merged by rebase"
fi
# Auto-merge is allowed: a pull request on which somebody turns it on merges once the required checks pass.
if [ "$(jq '.allow_auto_merge' <<< "$repo")" != true ]; then
  gh api -X PATCH "repos/$GH_REPO" -F allow_auto_merge=true > /dev/null
  echo "changed: auto-merge is allowed"
fi
# Both calls do nothing when the setting is already on.
gh api -X PUT "repos/$GH_REPO/vulnerability-alerts" > /dev/null
gh api -X PUT "repos/$GH_REPO/automated-security-fixes" > /dev/null

# The environments that hold secrets, only for jobs of main: a workflow of another branch runs before
# anybody has read it and must not get them. GitHub makes an environment without a rule when a job names
# one that does not exist, so the rule is checked on every run.
policy='{"protected_branches":false,"custom_branch_policies":true}'
for name in agent production review; do
  path="repos/$GH_REPO/environments/$name"
  env=$(gh api "$path" 2> /dev/null || echo '{}')
  if [ "$(jq -cS '.deployment_branch_policy // {} | {custom_branch_policies, protected_branches}' <<< "$env")" != "$(jq -cS . <<< "$policy")" ]; then
    jq -cn --argjson p "$policy" '{deployment_branch_policy: $p}' | gh api -X PUT "$path" --input - > /dev/null
    echo "changed: the environment $name is only for the branches of its list"
  fi
  branches=$(gh api "$path/deployment-branch-policies")
  for id in $(jq -r '.branch_policies[] | select(.type != "branch" or .name != "main") | .id' <<< "$branches"); do
    gh api -X DELETE "$path/deployment-branch-policies/$id" > /dev/null
    echo "changed: removed the branch rule $id from the environment $name"
  done
  if ! jq -e 'any(.branch_policies[]; .type == "branch" and .name == "main")' <<< "$branches" > /dev/null; then
    gh api -X POST "$path/deployment-branch-policies" -f name=main -f type=branch > /dev/null
    echo "changed: the environment $name is for main"
  fi
done

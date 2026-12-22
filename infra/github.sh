#!/usr/bin/env bash
# The required checks of the branch protection of main and the Dependabot security updates, from
# the list below. A new check is added here, in the commit that adds it. The environment `agent`,
# which holds the key of the GitHub App of the agents (infra/github-app.sh), only for jobs of main.
# Needs: GH_TOKEN (administration: write), GH_REPO. Prints "changed: ..." per change.
set -euo pipefail
: "${GH_TOKEN:?}" "${GH_REPO:?}"
checks='["analyze (java-kotlin)","analyze (javascript-typescript)","build","commit-messages","dast","harness-integrity","iast","image-scan","license-scan","policy","secret-scan","smells"]'

current=$(gh api "repos/$GH_REPO/branches/main/protection/required_status_checks")
if [ "$(jq -c '.contexts | sort' <<< "$current")" != "$checks" ]; then
  jq -cn --argjson c "$checks" --argjson s "$(jq '.strict' <<< "$current")" '{strict: $s, contexts: $c}' \
    | gh api -X PATCH "repos/$GH_REPO/branches/main/protection/required_status_checks" --input - > /dev/null
  echo "changed: required checks of main are now $checks"
fi
# Both calls do nothing when the setting is already on.
gh api -X PUT "repos/$GH_REPO/vulnerability-alerts" > /dev/null
gh api -X PUT "repos/$GH_REPO/automated-security-fixes" > /dev/null

# The environment of the agents: a workflow of another branch must not get the key of the App.
policy='{"protected_branches":false,"custom_branch_policies":true}'
env=$(gh api "repos/$GH_REPO/environments/agent" 2> /dev/null || echo '{}')
if [ "$(jq -cS '.deployment_branch_policy // {} | {custom_branch_policies, protected_branches}' <<< "$env")" != "$(jq -cS . <<< "$policy")" ]; then
  jq -cn --argjson p "$policy" '{deployment_branch_policy: $p}' \
    | gh api -X PUT "repos/$GH_REPO/environments/agent" --input - > /dev/null
  echo "changed: the environment agent is only for the branches of its list"
fi
branches=$(gh api "repos/$GH_REPO/environments/agent/deployment-branch-policies")
for id in $(jq -r '.branch_policies[] | select(.type != "branch" or .name != "main") | .id' <<< "$branches"); do
  gh api -X DELETE "repos/$GH_REPO/environments/agent/deployment-branch-policies/$id" > /dev/null
  echo "changed: removed the branch rule $id from the environment agent"
done
if ! jq -e 'any(.branch_policies[]; .type == "branch" and .name == "main")' <<< "$branches" > /dev/null; then
  gh api -X POST "repos/$GH_REPO/environments/agent/deployment-branch-policies" -f name=main -f type=branch > /dev/null
  echo "changed: the environment agent is for main"
fi

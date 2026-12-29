#!/usr/bin/env bash
# Test of .github/dependabot-sweep.sh against a fake gh: which pull request of Dependabot is merged,
# rebased, given to the agent or left alone. No network.
set -uo pipefail
script=$(cd "$(dirname "$0")" && pwd)/dependabot-sweep.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
failed=0
mkdir "$T/bin"
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
echo "token=$GH_TOKEN $*" | tr '\n' ' ' >> "$T/calls"; echo >> "$T/calls"
jq=.; args=("$@")
for i in "${!args[@]}"; do [ "${args[$i]}" = --jq ] && jq=${args[$((i + 1))]}; done
case "$*" in
  "pr comment"*) exit 0 ;;
  "pr list"*) key=list ;;
  "pr checks"*) key=checks ;;
  "pr view"*) key=view ;;
  "run list --commit"*) key=runs ;;
  "run list --workflow"*) key=main_runs ;;
  *"/compare/main..."*) key=compare ;;
  *"/compare/"*) key=since ;;
esac
command jq -r ".$key | $jq" "$T/state.json"
GH
chmod +x "$T/bin/gh"
export T PATH="$T/bin:$PATH" GH_REPO=o/r GH_TOKEN=read REBASE_TOKEN=rebase GITHUB_OUTPUT=$T/output SWEEP_PAUSE=0

# expect NAME BROKEN READY ASKED JQ: the state is a green pull request, changed by JQ
expect() {
  : > "$T/calls"; : > "$T/output"
  jq -n '{list: [{number: 5, headRefName: "dependabot/x"}], checks: [{bucket: "pass"}], runs: [{status: "completed"}],
    view: {headRefOid: "abc", mergeStateStatus: "CLEAN", comments: [],
      commits: [{committedDate: "2026-01-02T00:00:00Z", authors: [{login: "dependabot[bot]"}]}]},
    main_runs: [{status: "completed", conclusion: "success"}],
    compare: {behind_by: 2, merge_base_commit: {sha: "basesha"}}, since: {commits: []}}' | jq "$5" > "$T/state.json"
  local asked=no code
  "$script" > "$T/out" 2>&1; code=$?
  grep -q '^token=rebase pr comment 5 --body @dependabot rebase' "$T/calls" && asked=yes
  if [ "$code" = 0 ] && grep -qx "broken=$2" "$T/output" && grep -qx "ready=$3" "$T/output" && [ "$asked" = "$4" ] \
    && ! grep -q '^token=read pr comment' "$T/calls"; then echo "ok   $1"
  else echo "FAIL $1"; cat "$T/out" "$T/output" | sed 's/^/  /'; failed=1; fi
}
red='.checks = [{bucket: "fail"}]'
ago() { jq -nr --argjson hours "$1" 'now - $hours * 3600 | floor | todate'; }
request() { echo ".view.comments = [{body: \"@dependabot rebase\", createdAt: \"$1\", author: {login: \"$2\"}}]"; }

expect "a green one that was left behind is merged" "" "5@abc" no .
expect "also when only a check that is not required failed" "" "5@abc" no '.view.mergeStateStatus = "UNSTABLE"'
expect "not while a workflow runs" "" "" no '.runs += [{status: "in_progress"}]'
expect "not with a commit of somebody else" "" "" no '.view.commits += [{committedDate: "2026-01-03", authors: [{login: "x"}]}]'
expect "not without a known author" "" "" no '.view.commits[0].authors = []'
expect "one with a conflict is left alone" "" "" no '.view.mergeStateStatus = "DIRTY"'
expect "a state that stays unknown is left alone" "" "" no '.view.mergeStateStatus = "UNKNOWN"'
expect "a missing required check asks for a rebase" "" "" yes '.view.mergeStateStatus = "BLOCKED"'
expect "but not while a workflow runs" "" "" no '.view.mergeStateStatus = "BLOCKED" | .runs[0].status = "queued"'
expect "and only once a day" "" "" no ".view.mergeStateStatus = \"BLOCKED\" | $(request "$(ago 23)" somebody)"
expect "a request that Dependabot ignored for a day is made again" "" "" yes ".view.mergeStateStatus = \"BLOCKED\" | $(request "$(ago 25)" somebody)"
expect "a request that Dependabot refused does not count" "" "" yes ".view.mergeStateStatus = \"BLOCKED\" | $(request "$(ago 1)" github-actions)"
expect "a request before the last push does not count" "" "" yes ".view.mergeStateStatus = \"BLOCKED\" | $(request "$(ago 1)" somebody) | .view.commits[0].committedDate = \"$(ago 0)\""
expect "red on a green base goes to the agent" "5" "" no "$red"
expect "red with a fix on main is rebased" "" "" yes "$red | .since.commits = [{commit: {message: \"fix: x\"}}]"
expect "another update on main is no fix" "5" "" no "$red | .since.commits = [{commit: {message: \"build(deps): y\"}}]"
expect "red on a red base is rebased" "" "" yes "$red | .main_runs[0].conclusion = \"failure\""
expect "not while the CI of the base runs" "" "" no "$red | .main_runs = [{status: \"in_progress\", conclusion: \"\"}]"
expect "not when it is not behind main" "" "" no "$red | .main_runs[0].conclusion = \"failure\" | .compare.behind_by = 0"
expect "no pull request, nothing to do" "" "" no '.list = []'
exit "$failed"

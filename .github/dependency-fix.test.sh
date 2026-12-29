#!/usr/bin/env bash
# Test of .github/dependency-fix.sh against a fake gh and throwaway repositories: who may start the
# agent, one issue per pull request, one second run, and which bundles are pushed. No network.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
script=$root/.github/dependency-fix.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=$T/gitconfig GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
git config --file "$T/gitconfig" protocol.file.allow always
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
# has/lacks NAME PATTERN FILE
has() { if grep -qE -- "$2" "$3"; then check "$1" ok; else check "$1" no; sed 's/^/  /' "$3"; fi; }
lacks() { if grep -qE -- "$2" "$3"; then check "$1" no; sed 's/^/  /' "$3"; else check "$1" ok; fi; }

# The fake gh logs its token and arguments in one line and answers from files; --jq is applied like gh does.
mkdir "$T/bin"
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
echo "token=$GH_TOKEN $*" | tr '\n' ' ' >> "$T/calls"; echo >> "$T/calls"
jq=. file=/dev/null
args=("$@")
for i in "${!args[@]}"; do [ "${args[$i]}" = --jq ] && jq=${args[$((i + 1))]}; done
case "$*" in
  *"-X POST repos/o/r/issues --jq"*) file=$T/created.json ;;
  *"-X "*) ;;
  *"issues?creator="*) file=$T/issues.json ;;
  "api repos/o/r/issues/12"*) file=$T/issue.json ;;
  "api repos/o/r/pulls/"*) file=$T/pull.json ;;
  "api repos/o/r/commits/main"*) echo '{"sha":"mainsha"}' > "$T/main.json"; file=$T/main.json ;;
  "pr checks"*) file=$T/checks.json ;;
esac
[ "$file" = /dev/null ] || command jq -r "$jq" "$file"
GH
chmod +x "$T/bin/gh"
export T PATH="$T/bin:$PATH" GH_REPO=o/r GH_TOKEN=read APP_TOKEN=app RUN_URL=run
reset() { : > "$T/calls"; : > "$T/output"; }
export GITHUB_OUTPUT=$T/output

# --- issue ---
marker='<!-- dependency-fix pr=50 dependency=\"knip in /frontend\" -->'
echo '{"title":"build(deps-dev): Bump knip from 6.57.0 to 7.0.0 in /frontend"}' > "$T/pull.json"
echo '{"number":99}' > "$T/created.json"
echo '[{"name":"build","bucket":"fail","link":"https://github.com/o/r/actions/runs/5/job/6"},{"name":"policy","bucket":"pass","link":"x"}]' > "$T/checks.json"
cat > "$T/issues.json" <<JSON
[{"number":12,"state":"open","body":"$marker\ntext"},
 {"number":13,"state":"open","body":"<!-- dependency-fix pr=51 dependency=\"vite in /frontend\" -->"},
 {"number":14,"state":"closed","body":"<!-- dependency-fix pr=49 dependency=\"knip in /frontend\" -->"},
 {"number":15,"state":"open","body":null},
 {"number":16,"state":"open","body":"$marker","pull_request":{}}]
JSON
reset; "$script" issue 60 > "$T/out" 2>&1
has "the issue is made with the token of the App" '^token=app api -X POST repos/o/r/issues ' "$T/calls"
has "it has the marker, the goal, the red check and the run" \
  'pr=60 dependency="knip in /frontend" -->.*`knip` from `6.57.0` to `7.0.0` in `/frontend`.*Red checks: `build` .*runs/5 ' "$T/calls"
has "the open issue of the older version is closed" 'PATCH repos/o/r/issues/12 .*state=closed' "$T/calls"
lacks "no other issue is closed" 'PATCH repos/o/r/issues/1[3-6]' "$T/calls"
reset; "$script" issue 50 49 > "$T/out" 2>&1
lacks "a pull request with an issue, open or closed, gets no second one" '-X ' "$T/calls"
echo '{"title":"build(deps): Bump eclipse-temurin from `4ed132f` to `daac588`"}' > "$T/pull.json"
reset; "$script" issue 61 > "$T/out" 2>&1
has "a digest in the root directory is parsed" 'dependency="eclipse-temurin in /" -->.*from `4ed132f` to `daac588`' "$T/calls"
echo '{"title":"build(deps): Bump the \"x\" --> group with 2 updates"}' > "$T/pull.json"
reset; "$script" issue 62 > "$T/out" 2>&1
has "another title is the goal, without a dependency" 'dependency="" -->.*Take over the update "Bump the x -- group with 2 updates"' "$T/calls"
lacks "and closes nothing" 'PATCH' "$T/calls"

# --- close-done ---
echo '{"state":"open","merged":false}' > "$T/pull.json"
reset; "$script" close-done > "$T/out" 2>&1
lacks "an issue stays open while its pull request is open" '-X ' "$T/calls"
echo '{"state":"closed","merged":true}' > "$T/pull.json"
reset; "$script" close-done > "$T/out" 2>&1
has "it is closed when its pull request is merged" 'PATCH repos/o/r/issues/12 .*state=closed .*state_reason=completed' "$T/calls"
has "with the reason" 'POST repos/o/r/issues/12/comments .*#50 is merged' "$T/calls"
lacks "a closed issue, one of somebody else and a pull request are left alone" '-X [A-Z]+ repos/o/r/issues/1[456]' "$T/calls"
echo '{"state":"closed","merged":false}' > "$T/pull.json"
reset; "$script" close-done > "$T/out" 2>&1
has "it is closed when its pull request was closed" 'PATCH repos/o/r/issues/12 .*state_reason=not_planned' "$T/calls"

# --- retry-postgres ---
printf '#!/bin/sh\necho "$*" >> "$T/calls"\nprintf "${HUB:-200}"\n' > "$T/bin/curl"; chmod +x "$T/bin/curl"
cp "$T/issues.json" "$T/issues.before"
echo '[{"number":12,"state":"open","body":"<!-- dependency-fix pr=50 dependency=\"postgres in /infra/postgres\" -->"},
 {"number":13,"state":"open","body":"<!-- dependency-fix pr=51 dependency=\"vite in /frontend\" -->"}]' > "$T/issues.json"
# retry LABELS VERSION HUB
retry() {
  jq -n --argjson l "$1" '{labels: $l}' > "$T/issue.json"
  jq -n --arg v "$2" '{title: "build(deps): Bump postgres from 18-alpine to \($v) in /infra/postgres"}' > "$T/pull.json"
  reset; HUB=$3 FLY_IMAGE_RETRY_DELAY=0 "$script" retry-postgres > "$T/out" 2>&1 || check "retry-postgres $*: exit code" no
}
human='[{"name":"needs-human"}]' waits='[{"name":"needs-human"},{"name":"waits-for-fly-image"}]'
start='workflow run' change='workflow run|-X '
retry "$human" 99-alpine 404
has "an update without an image on Fly waits for it" 'issues/12/labels .*waits-for-fly-image' "$T/calls"
has "for the version of the update" 'postgres-flex/tags/99$' "$T/calls"
lacks "and the agent does not start" "$start" "$T/calls"
retry "$waits" 99-alpine 404; lacks "it is marked once" "$change" "$T/calls"
retry "$waits" 99-alpine 200
has "the agent starts when the image is there" 'workflow run dependency-fix.yml --ref main -f issue=12' "$T/calls"
has "and only once: the mark is gone" 'DELETE repos/o/r/issues/12/labels/waits-for-fly-image' "$T/calls"
lacks "another update does not start" 'issue=13' "$T/calls"
retry "$human" 99-alpine 200; lacks "a handover for another reason stays with the human" "$change" "$T/calls"
retry "$human" 99-alpine 500; lacks "no answer of Docker Hub is no missing image" "$change" "$T/calls"
retry "$waits" 99-alpine 500; lacks "and no image" "$change" "$T/calls"
retry '[]' 99-alpine 404; lacks "nothing happens while the agent works on it" "$change" "$T/calls"
retry "$waits" 1-alpine 200; lacks "nor for the version that production has" "$change" "$T/calls"
retry "$waits" latest 200; lacks "nor without a version" "$change" "$T/calls"
mv "$T/issues.before" "$T/issues.json"

# --- start ---
issue() { # issue <login> <state> <body> <labels>
  jq -n --arg u "$1" --arg s "$2" --arg b "$3" --argjson l "$4" '{user:{login:$u},state:$s,body:$b,labels:$l}' > "$T/issue.json"
}
bot='fourteen-harness-author[bot]' good='<!-- dependency-fix pr=50 dependency="x in /" -->
text'
export HAS_OAUTH_TOKEN=true HAS_API_KEY=true
begin() { reset; env "$@" "$script" start > "$T/out" 2>&1; }
issue "$bot" open "$good" '[]'
begin ISSUE=12
has "an issue of the App starts the agent" '^go=true$' "$T/output"
has "on the commit of main" '^base=mainsha$' "$T/output"
has "with the pull request of the marker" '^pr=50$' "$T/output"
has "the subscription comes first" '^billing=subscription$' "$T/output"
begin ISSUE=12 HAS_OAUTH_TOKEN=false
has "without it the API key" '^billing=api$' "$T/output"
begin ISSUE=12 HAS_OAUTH_TOKEN=false HAS_API_KEY=false; code=$?
if [ "$code" -ne 0 ]; then check "without both it fails" ok; else check "without both it fails" no; fi
has "and hands over" 'labels\[\]=needs-human' "$T/calls"
lacks "and does not start" '^go=true$' "$T/output"
issue stranger open "$good" '[]'; begin ISSUE=12
has "an issue of somebody else with the marker does not start it" '^go=false$' "$T/output"
issue "$bot" open "text
$good" '[]'; begin ISSUE=12
has "a marker that is not the first line does not start it" '^go=false$' "$T/output"
issue "$bot" closed "$good" '[]'; begin ISSUE=12
has "a closed issue does not start it" '^go=false$' "$T/output"
issue "$bot" open "$good" '[]'; begin BRANCH=agent/dependency-12 SHA=headsha
has "a red pull request starts the second run on its commit" '^base=headsha$' "$T/output"
has "and is remembered" 'labels\[\]=agent-retry' "$T/calls"
issue "$bot" open "$good" '[{"name":"agent-retry"}]'; begin BRANCH=agent/dependency-12 SHA=headsha
has "there is no third run" '^go=false$' "$T/output"
has "but a human" 'labels\[\]=needs-human' "$T/calls"
issue "$bot" open "$good" '[{"name":"agent-retry"},{"name":"needs-human"}]'; begin BRANCH=agent/dependency-12 SHA=headsha
lacks "who is called once" '-X POST' "$T/calls"
begin ISSUE=12
has "a human can start it again" '^go=true$' "$T/output"
has "and the second run is possible again" 'DELETE repos/o/r/issues/12/labels/agent-retry' "$T/calls"
has "also without the label for a human" 'DELETE repos/o/r/issues/12/labels/needs-human' "$T/calls"
begin ISSUE=12/comments
has "only with a number" '^go=false$' "$T/output"
lacks "and nothing is asked" 'repos/' "$T/calls"
begin BRANCH=agent/dependency-12x SHA=headsha
has "another branch does not start it" '^go=false$' "$T/output"

# --- collect, check, publish ---
issue "$bot" open "$good" '[]'
git init -q -b main "$T/origin"
mkdir -p "$T/origin/.github/workflows"
cat > "$T/origin/.github/workflows/ci.yml" <<'YAML'
on: pull_request
permissions:
  contents: read
jobs:
  a:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/setup-java@1111111111111111111111111111111111111111 # v1
        with:
          java-version: 25
      - if: false
        run: echo hello
YAML
(cd "$T/origin" && echo a > a && git add . && git commit -q -m base)
git clone -q "$T/origin" "$T/agent"; git clone -q "$T/origin" "$T/publish"
base=$(git -C "$T/origin" rev-parse HEAD)
# The URL of GitHub points to a local repository, with the pull request of Dependabot.
git config --file "$T/gitconfig" "url.$T/.insteadOf" https://github.com/o/
git clone -q --bare "$T/origin" "$T/r.git"
green='{"type":"result","subtype":"success","is_error":false,"structured_output":{"green":true,"summary":"All green"}}'
# collect NAME RESULT [TEXT]: without TEXT a bundle is expected, with it the reason
collect() {
  rm -rf "$T/dir"; printf '%s' "$2" > "$T/result.json"
  (cd "$T/agent" && "$script" collect "$T/result.json" "$T/dir" "$base") > "$T/out" 2>&1
  if [ -n "${3:-}" ]; then
    if grep -qF -- "$3" "$T/dir/reason.md" && [ ! -e "$T/dir/fix.bundle" ]; then check "$1" ok; else check "$1" no; cat "$T/out"; fi
  elif [ -s "$T/dir/fix.bundle" ] && [ ! -e "$T/dir/reason.md" ]; then check "$1" ok; else check "$1" no; cat "$T/out"; fi
}
# verify NAME CODE [TEXT]: check in the other clone
verify() {
  reset; (cd "$T/publish" && REASON_FILE=$T/reason BASE=$base ISSUE=12 PR=50 "$script" check "$T/dir") > "$T/out" 2>&1; local code=$?
  if [ "$code" -eq "$2" ] && { [ -z "${3:-}" ] || grep -qF -- "$3" "$T/reason"; }; then check "$1" ok; else check "$1" no; cat "$T/out"; fi
}
in_agent() { git -C "$T/agent" "$@"; }
fresh() { in_agent switch -q -C fix "$base"; in_agent clean -qfd; }

fresh
collect "no commit is a reason" "$green" "no commit"
collect "an empty result is a reason" "" "without a result"
collect "a reached limit is a reason" '{"subtype":"success","is_error":true,"result":"usage limit reached"}' "usage limit reached"
collect "too many turns are a reason" '{"subtype":"error_max_turns","is_error":false}' "error_max_turns"
collect "an agent that is not green gives its reason" \
  '{"subtype":"success","is_error":false,"structured_output":{"green":false,"summary":"No Fly image"}}' "No Fly image"
verify "a reason is handed on" 1 "No Fly image"
rm -rf "$T/dir"; verify "an artifact that is missing is a reason" 1 "delivered nothing"
echo b > "$T/agent/b"; collect "a file that is not committed is a reason" "$green" "not committed"
in_agent add .; in_agent commit -q -m "build(deps): b"; collect "commits become a bundle" "$green"
verify "a bundle on the base passes" 0
lacks "without the permission for workflows" 'workflows' "$T/output"
if [ -z "$(git -C "$T/publish" status --porcelain)" ] && [ ! -e "$T/publish/b" ]; then check "nothing of it is checked out" ok
else check "nothing of it is checked out" no; fi

# publish
echo '{"title":"build(deps): Bump x from 1 to 2"}' > "$T/pull.json"
publish() { reset; (cd "$T/publish" && ISSUE=12 PR=50 ATTEMPT=$1 "$script" publish "$T/dir") > "$T/out" 2>&1; }
publish 1
if [ "$(git -C "$T/r.git" rev-parse agent/dependency-12)" = "$(in_agent rev-parse HEAD)" ]; then check "the commits are pushed" ok
else check "the commits are pushed" no; cat "$T/out"; fi
has "the pull request has the title of Dependabot" 'POST repos/o/r/pulls -f title=build\(deps\): Bump x from 1 to 2 -f head=agent/dependency-12 -f base=main' "$T/calls"
has "it closes the issue and has the summary" '^Closes #12$|^All green$' "$T/dir/body.md"
echo c > "$T/agent/c"; in_agent add .; in_agent commit -q -m "fix: c"; collect "a second run gives a bundle" "$green"
verify "it passes" 0; publish 2
lacks "a second run opens no second pull request" 'repos/o/r/pulls' "$T/calls"
fresh; echo d > "$T/agent/d"; in_agent add .; in_agent commit -q -m "fix: d"; collect "another history" "$green"; verify "passes the form" 0
if publish 2; then check "but does not overwrite the branch" no; else check "but does not overwrite the branch" ok; fi

fresh; mkdir -p "$T/agent/.github/workflows"; echo x > "$T/agent/.github/workflows/x.yml"; in_agent add .; in_agent commit -q -m w
in_agent rm -q .github/workflows/x.yml; in_agent commit -q -m "gone again"
collect "a workflow in any commit" "$green"; verify "passes" 0
has "and asks for the permission" '^workflows=write$' "$T/output"

# What the agent may change in a workflow (the rules: policy/agent_workflow_test.rego).
ci=.github/workflows/ci.yml
v2=2222222222222222222222222222222222222222
(cd "$T/origin" && git switch -q -c bot && sed -i "s/@1*/@$v2/" $ci && git commit -q -am bump && git push -q "$T/r.git" HEAD:refs/pull/50/head)
# workflow NAME CODE TEXT SED...: a commit that changes ci.yml with sed
workflow() {
  local name=$1 code=$2 text=$3; shift 3
  fresh; sed -i "$@" "$T/agent/$ci"; in_agent commit -q -am w
  collect "$name" "$green" > "$T/collected" || cat "$T/collected"
  verify "$name" "$code" "$text"
}
workflow "the version of Dependabot and a changed input pass" 0 "" -e "s/@1* # v1/@$v2 # v2/" -e 's/java-version: 25/java-version: 26/'
has "with the permission for workflows" '^workflows=write$' "$T/output"
workflow "a version of somebody else is refused" 1 "job a, step 1: uses an action or a version" "s/@1*/@3333333333333333333333333333333333333333/"
workflow "more rights are refused" 1 "ci.yml: more changes than versions and inputs" 's/contents: read/contents: write/'
lacks "without the permission for workflows" 'workflows' "$T/output"
workflow "another command is refused" 1 "only a human may make" 's/echo hello/echo bye/'
workflow "a new expression is refused" 1 "an input has a new expression" 's/java-version: 25/java-version: ${{ secrets.X }}/'
workflow "a value that GitHub reads as a text is refused" 1 "read differently" 's/if: false/if: no/'
workflow "a line break that only one parser knows is refused" 1 "read differently" 's/# v1/# v1\xe2\x80\xa8/'
workflow "a file that is no YAML is refused" 1 "cannot be compared" 's/^jobs:/jobs: [/'
fresh; cp "$T/agent/$ci" "$T/agent/.github/workflows/new.yml"; in_agent add .; in_agent commit -q -m w
collect "a new workflow" "$green"; verify "is refused" 1 "add, delete or replace the workflow new.yml"
fresh; in_agent rm -q "$ci"; in_agent commit -q -m w
collect "a deleted workflow" "$green"; verify "is refused too" 1 "add, delete or replace the workflow ci.yml"
fresh; ln -sf ../../a "$T/agent/$ci"; in_agent commit -q -am w
collect "a workflow that becomes a link" "$green"; verify "is refused as well" 1 "add, delete or replace the workflow ci.yml"

fresh; in_agent switch -q -c side; echo s > "$T/agent/s"; in_agent add .; in_agent commit -q -m s
in_agent switch -q fix; echo m > "$T/agent/m"; in_agent add .; in_agent commit -q -m m; in_agent merge -q --no-edit side
collect "a merge commit" "$green"; verify "is refused" 1 "merge commit"
in_agent switch -q --orphan alone; echo o > "$T/agent/o"; in_agent add .; in_agent commit -q -m o
collect "a history of its own" "$green"; verify "is refused as well" 1 "do not build on"
issue "$bot" closed "$good" '[]'; verify "nothing is published for a closed issue" 1 "closed while the agent worked"

exit "$failed"

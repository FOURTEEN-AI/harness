#!/usr/bin/env bash
# The deterministic half of the Dependabot agent (.github/workflows/dependency-fix.yml): everything
# around the agent that must not depend on what the agent, a changelog or a stranger writes. The
# agent itself follows the skill .claude/skills/dependency-fix.
#
#   dependency-fix.sh issue <pull request>...
#       One issue per red Dependabot pull request, never a second one. An open issue for an older
#       version of the same dependency is closed. Written with APP_TOKEN: an issue made with the
#       GITHUB_TOKEN starts no workflow.
#   dependency-fix.sh close-done
#       Closes every open issue whose Dependabot pull request is merged or closed: nothing is left to do.
#   dependency-fix.sh retry-postgres
#       For a new major version of PostgreSQL that the agent gave back to a human. While Fly has no image
#       of it, the issue gets the label waits-for-fly-image. When the image is there, an issue with that
#       label starts the agent once more and loses it. One that was handed over with the image there
#       has another reason, and stays with the human.
#   dependency-fix.sh start
#       Decides whether the agent runs, for ISSUE (first run, or started again) or for BRANCH and SHA (its pull
#       request is red: once more, then a human). Only for open issues of the App with the marker.
#       Outputs: go, issue, pr, attempt, base (the commit the agent starts from), billing.
#   dependency-fix.sh collect <result.json> <dir> <base>
#       After the agent: its commits as a Git bundle, or the reason why there is none, in <dir>.
#   dependency-fix.sh check <dir>
#       Before the push: the form of the bundle. Never checks out or runs what is in it.
#       A changed workflow passes only when policy/agent_workflow.rego allows it (needs Conftest).
#       Output: workflows=write when a commit changes a workflow.
#   dependency-fix.sh publish <dir>
#       Pushes the commits and opens the pull request (GH_TOKEN of the App).
#   dependency-fix.sh give-up <issue> <reason>
#       Comment and label needs-human.
#
# Needs: GH_REPO, GH_TOKEN, and per command the variables named there; GITHUB_OUTPUT for the outputs.
# Test: .github/dependency-fix.test.sh.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)

app='fourteen-harness-author[bot]'
marker_re='<!-- dependency-fix pr=([0-9]+) dependency="([^"]*)" -->'
retry_label=agent-retry
human_label=needs-human
fly_label=waits-for-fly-image
bundle_ref=refs/heads/dependency-fix-result

output() { echo "$1=$2" >> "${GITHUB_OUTPUT:-/dev/stdout}"; }
# Why nothing is published; the workflow hands it to `give-up`.
fail() { echo "dependency-fix: $1" >&2; echo "$1" > "${REASON_FILE:-/dev/null}"; exit 1; }

label() {  # label <issue> <name> <description>
  gh label create "$2" --color d93f0b --description "$3" > /dev/null 2>&1 || true # it exists
  gh api -X POST "repos/$GH_REPO/issues/$1/labels" -f "labels[]=$2" > /dev/null
}

give_up() {  # give_up <issue> <reason>
  # The reason can be a long text of the agent; a comment holds 65536 characters.
  gh api -X POST "repos/$GH_REPO/issues/$1/comments" -f "body=The agent hands over to a human (${RUN_URL:-no run}):

${2:0:5000}" > /dev/null
  label "$1" "$human_label" "An agent could not finish this"
}

# The issues of the App that carry the marker, as lines "number<TAB>state<TAB>pr<TAB>dependency".
agent_issues() {
  # shellcheck disable=SC2016 # a jq program
  gh api --paginate "repos/$GH_REPO/issues?creator=fourteen-harness-author%5Bbot%5D&state=all&per_page=100" --jq '
    .[] | select(.pull_request | not) | . as $i
    | ((.body // "") | capture("^<!-- dependency-fix pr=(?<pr>[0-9]+) dependency=\"(?<dep>[^\"]*)\" -->"))
    | [($i.number | tostring), $i.state, .pr, .dep] | @tsv'
}

create_issue() {  # create_issue <pull request>
  local pr=$1 title subject dependency="" goal failed run issues number old state old_pr old_dependency
  issues=$(agent_issues)
  if grep -qx "$pr" <(cut -f3 <<< "$issues"); then echo "#$pr: has its issue already"; return; fi

  title=$(gh api "repos/$GH_REPO/pulls/$pr" --jq .title | tr -d '`"<>\r\n')
  subject=${title#*: }
  goal="Take over the update \"$subject\""
  if [[ $subject =~ ^Bump\ ([^ ]+)\ from\ ([^ ]+)\ to\ ([^ ]+)(\ in\ (/[^ ]*))?$ ]]; then
    dependency="${BASH_REMATCH[1]} in ${BASH_REMATCH[5]:-/}"
    goal="Take over the update of \`${BASH_REMATCH[1]}\` from \`${BASH_REMATCH[2]}\` to \`${BASH_REMATCH[3]}\` in \`${BASH_REMATCH[5]:-/}\`"
  fi
  failed=$(gh pr checks "$pr" --required --json name,bucket,link \
    --jq '[.[] | select(.bucket == "fail" or .bucket == "cancel")]')
  run=$(jq -r '[.[].link | select(contains("/actions/runs/"))] | first // "" | sub("/job/.*"; "")' <<< "$failed")

  number=$(GH_TOKEN="$APP_TOKEN" gh api -X POST "repos/$GH_REPO/issues" --jq .number \
    -f "title=Dependency update: $subject" -f "body=<!-- dependency-fix pr=$pr dependency=\"$dependency\" -->
$goal, so that every required check is green.

- Pull request of Dependabot: #$pr
- Red checks: $(jq -r 'map("`" + .name + "`") | join(", ")' <<< "$failed")
- CI run: ${run:-see the pull request}

A rebase does not help: the update itself breaks the build. The agent of \`dependency-fix.yml\` works on
this issue with the skill \`dependency-fix\` and opens a pull request of its own. The one of Dependabot
stays open; Dependabot closes it when the update is on \`main\`.")
  echo "#$pr: opened issue #$number"

  # Without a parsed name nothing is known to be the same dependency.
  [ -n "$dependency" ] || return 0
  while IFS=$'\t' read -r old state old_pr old_dependency; do
    [ "$state" = open ] && [ "$old_dependency" = "$dependency" ] && [ "$old_pr" -lt "$pr" ] || continue
    GH_TOKEN="$APP_TOKEN" gh api -X POST "repos/$GH_REPO/issues/$old/comments" \
      -f "body=Replaced by #$number, which is for a newer version. A pull request for this issue is not needed any more." > /dev/null
    GH_TOKEN="$APP_TOKEN" gh api -X PATCH "repos/$GH_REPO/issues/$old" -f state=closed -f state_reason=not_planned > /dev/null
    echo "#$pr: closed issue #$old, an older version of $dependency"
  done <<< "$issues"
}

close_done() {
  local issues number state pr dependency pull reason why
  issues=$(agent_issues)
  while IFS=$'\t' read -r number state pr dependency; do
    [ "$state" = open ] || continue
    pull=$(gh api "repos/$GH_REPO/pulls/$pr" --jq 'if .merged then "merged" else .state end')
    case $pull in
      merged) reason=completed why="#$pr is merged, the update is on \`main\`." ;;
      closed) reason=not_planned why="#$pr was closed without a merge. This issue is not needed any more." ;;
      *) continue ;;
    esac
    gh api -X POST "repos/$GH_REPO/issues/$number/comments" -f "body=$why" > /dev/null
    gh api -X PATCH "repos/$GH_REPO/issues/$number" -f state=closed -f "state_reason=$reason" > /dev/null
    echo "closed issue #$number: #$pr is $pull"
  done <<< "$issues"
}

retry_postgres() {
  local issues number state pr dependency title major labels production answer
  production=$(tr -d '[:space:]' < "$root/infra/postgres/production")
  issues=$(agent_issues)
  while IFS=$'\t' read -r number state pr dependency; do
    [ "$state" = open ] && [ "$dependency" = "postgres in /infra/postgres" ] || continue
    labels=$(gh api "repos/$GH_REPO/issues/$number" --jq '.labels[].name')
    # Without needs-human the agent still works on it, or its pull request waits for the review.
    if ! grep -qx "$human_label" <<< "$labels"; then echo "#$number: not with a human"; continue; fi
    title=$(gh api "repos/$GH_REPO/pulls/$pr" --jq .title)
    if ! [[ $title =~ \ to\ ([0-9]+)[^\ ]*\ in\ /infra/postgres$ ]]; then echo "#$number: no version in the title of #$pr"; continue; fi
    major=${BASH_REMATCH[1]}
    if [ "$major" -le "$production" ]; then echo "#$number: production has PostgreSQL $production already"; continue; fi
    if answer=$(POSTGRES_PRODUCTION_MAJOR=$major "$root/.github/postgres-fly-image.sh" 2>&1); then
      if ! grep -qx "$fly_label" <<< "$labels"; then echo "#$number: did not wait for the image, a human decides"; continue; fi
      gh workflow run dependency-fix.yml --ref main -f "issue=$number"
      gh api -X DELETE "repos/$GH_REPO/issues/$number/labels/$fly_label" > /dev/null
      echo "#$number: Fly has PostgreSQL $major, started the agent"
    elif [[ $answer != *"does not exist (yet)"* ]]; then
      echo "#$number: Docker Hub did not answer, the next run asks again"
    else
      grep -qx "$fly_label" <<< "$labels" || label "$number" "$fly_label" "The agent starts again when Fly has the image"
      echo "#$number: waits for the image of PostgreSQL $major"
    fi
  done <<< "$issues"
}

start() {
  local number=${ISSUE:-} attempt=1 base issue billing name
  if [ -n "${BRANCH:-}" ]; then
    [[ $BRANCH =~ ^agent/dependency-([0-9]+)$ ]] || { echo "$BRANCH is no branch of the agent"; output go false; return; }
    number=${BASH_REMATCH[1]}
    attempt=2
  fi
  [[ $number =~ ^[1-9][0-9]*$ ]] || { echo "\"$number\" is no number of an issue"; output go false; return 1; }
  issue=$(gh api "repos/$GH_REPO/issues/$number")
  # The repository is public: everybody can open an issue, and only the App starts the agent.
  if [ "$(jq -r .user.login <<< "$issue")" != "$app" ] || [ "$(jq -r .state <<< "$issue")" != open ] \
    || ! [[ $(jq -r '.body // ""' <<< "$issue" | head -1) =~ ^$marker_re ]]; then
    echo "#$number is no open issue of the App with the marker"
    output go false
    return
  fi
  output issue "$number"
  output pr "${BASH_REMATCH[1]}"
  output attempt "$attempt"

  if [ "$attempt" = 2 ]; then
    if jq -e --arg l "$human_label" 'any(.labels[]; .name == $l)' <<< "$issue" > /dev/null; then
      echo "#$number waits for a human already"
      output go false
      return
    fi
    if jq -e --arg l "$retry_label" 'any(.labels[]; .name == $l)' <<< "$issue" > /dev/null; then
      give_up "$number" "The pull request is red again after the second run of the agent: ${CI_URL:-}"
      output go false
      return
    fi
    base=$SHA
  else
    base=$(gh api "repos/$GH_REPO/commits/main" --jq .sha)
  fi

  # One of the two, never both: Claude Code would prefer the API key, silently.
  if [ "${HAS_OAUTH_TOKEN:-}" = true ]; then billing=subscription
  elif [ "${HAS_API_KEY:-}" = true ]; then billing=api
  else
    give_up "$number" "Neither CLAUDE_CODE_OAUTH_TOKEN nor ANTHROPIC_API_KEY is set."
    output go false
    exit 1
  fi
  if [ "$attempt" = 2 ]; then label "$number" "$retry_label" "The agent has had its second run"
  else
    # Started again, by hand or by retry-postgres: without the labels of the run before, or the second run would not happen.
    for name in "$human_label" "$retry_label"; do
      if jq -e --arg l "$name" 'any(.labels[]; .name == $l)' <<< "$issue" > /dev/null; then
        gh api -X DELETE "repos/$GH_REPO/issues/$number/labels/$name" > /dev/null
      fi
    done
  fi
  output billing "$billing"
  output base "$base"
  output go true
}

collect() {  # collect <result.json> <dir> <base>
  local result=$1 dir=$2 base=$3 reason=""
  mkdir -p "$dir"
  if ! jq -e 'type == "object"' "$result" > /dev/null 2>&1; then
    reason="The agent ended without a result (timeout or crash)."
  elif jq -e '.is_error == true or .subtype != "success"' "$result" > /dev/null; then
    # An expired token and a reached limit end here too: no silent change to the API key.
    reason=$(jq -r '"The run of the agent failed (\(.subtype)): \(.result // "no text")"' "$result")
  elif ! jq -e '.structured_output.green == true' "$result" > /dev/null; then
    reason=$(jq -r '.structured_output.summary // "The agent gave no result."' "$result")
  elif [ -n "$(git status --porcelain)" ]; then
    reason="The agent left changes that are not committed: $(git status --porcelain | head -20)"
  elif [ "$(git rev-list --count "$base..HEAD")" = 0 ]; then
    reason="The agent made no commit."
  fi
  if [ -n "$reason" ]; then
    echo "$reason" | tee "$dir/reason.md"
    return
  fi
  jq -r .structured_output.summary "$result" > "$dir/summary.md"
  git update-ref "$bundle_ref" HEAD
  git bundle create "$dir/fix.bundle" "$base..$bundle_ref"
}

# The pull request runs the workflows of the commits before anybody has read them. So only a new version
# from the pull request of Dependabot and changed inputs of an action pass, never more rights.
check_workflows() {  # needs BASE, PR
  local d name side ref added findings hint="The commits are in the artifact dependency-fix of the run."
  d=$(mktemp -d)
  mkdir "$d/old" "$d/new" "$d/bot"
  while IFS= read -r -d '' name; do
    [[ $name =~ ^\.github/workflows/[A-Za-z0-9._-]+\.ya?ml$ ]] || fail "The commits add or change a file in .github/workflows that is no workflow. $hint"
    for side in old new; do
      ref=$BASE; [ "$side" = old ] || ref=$bundle_ref
      [[ $(git ls-tree "$ref" -- "$name") == "100644 blob "* ]] || fail "The commits add, delete or replace the workflow ${name##*/}. $hint"
      git show "$ref:$name" > "$d/$side/${name##*/}"
    done
  done < <(git diff -z --no-renames --name-only "$BASE" "$bundle_ref" -- .github/workflows)
  [ -n "$(ls "$d/new")" ] || return 0 # changed and changed back

  # Conftest reads YAML 1.1 and GitHub YAML 1.2: `no` is false for the one and a text for the other, and
  # they do not agree on every line break. What they could read differently does not pass.
  added=$(git diff --no-renames --no-ext-diff --no-textconv --text -U0 "$BASE" "$bundle_ref" -- .github/workflows | sed -n '/^+++ /d; s/^+//p')
  if LC_ALL=C grep -qE '[^ -~]|!!' <<< "$added" \
    || grep -qiE '(^|[][{},:[:space:]-])(y|n|yes|no|on|off|~|0[0-9box][0-9a-f_]*)[[:space:]]*($|[],}#])' <<< "$added"; then
    fail "A changed line of a workflow has a value or a character that YAML parsers read differently. $hint"
  fi

  git fetch -q --no-tags "https://github.com/$GH_REPO.git" "+refs/pull/$PR/head:refs/dependency-fix/bot" \
    || fail "The pull request #$PR of Dependabot cannot be read."
  while IFS= read -r name; do
    [[ $name =~ ^\.github/workflows/[A-Za-z0-9._-]+\.ya?ml$ ]] || continue
    git show "refs/dependency-fix/bot:$name" > "$d/bot/${name##*/}"
  done < <(git ls-tree --name-only refs/dependency-fix/bot .github/workflows/)

  # Everything but a clean result counts as a finding, also a file that is no YAML.
  if ! findings=$(cd "$d" && conftest test --combine --no-color --policy "$root/policy" --namespace agent_workflow \
    --output json old new bot 2>&1); then
    findings=$(jq -r '.[].failures[]?.msg | "- " + .' <<< "$findings" 2> /dev/null) || findings=""
    fail "The update needs a change of a workflow that only a human may make. $hint
${findings:-- the workflows cannot be compared}"
  fi
}

check() {  # check <dir>; needs BASE, ISSUE, PR
  local dir=$1
  if [ -s "$dir/reason.md" ]; then fail "$(cat "$dir/reason.md")"; fi
  [ -s "$dir/fix.bundle" ] || fail "The agent delivered nothing (timeout or crash)."
  [ "$(gh api "repos/$GH_REPO/issues/$ISSUE" --jq .state)" = open ] || fail "The issue was closed while the agent worked."
  git bundle verify -q "$dir/fix.bundle" || fail "The bundle does not fit the repository."
  git -c transfer.fsckObjects=true fetch -q --no-tags "$dir/fix.bundle" "+$bundle_ref:$bundle_ref" \
    || fail "The bundle does not contain the commits."
  git merge-base --is-ancestor "$BASE" "$bundle_ref" || fail "The commits do not build on $BASE."
  [ "$(git rev-list --count "$BASE..$bundle_ref")" != 0 ] || fail "The bundle has no new commit."
  [ -z "$(git rev-list --merges "$BASE..$bundle_ref")" ] || fail "The bundle has a merge commit."
  # GitHub refuses a push that touches a workflow without this permission. Every commit counts.
  if [ -n "$(git log --format= --name-only "$BASE..$bundle_ref" -- .github/workflows)" ]; then
    check_workflows
    output workflows write
  fi
}

publish() {  # publish <dir>; needs ISSUE, PR, ATTEMPT, and check before it
  local dir=$1 branch="agent/dependency-$ISSUE" title
  gh auth setup-git
  # Without force: a commit that somebody else pushed meanwhile stays.
  git push "https://github.com/$GH_REPO.git" "$bundle_ref:refs/heads/$branch"
  [ "$ATTEMPT" = 1 ] || return 0
  title=$(gh api "repos/$GH_REPO/pulls/$PR" --jq .title)
  {
    echo "Closes #$ISSUE"
    echo
    echo "Takes over the update of #$PR, which Dependabot closes itself after the merge."
    echo
    head -c 20000 "$dir/summary.md"
    echo
    echo "Written by an agent (${RUN_URL:-}). Please check every \`Harness-Change:\` in the commits: it can loosen a gate."
  } > "$dir/body.md"
  gh api -X POST "repos/$GH_REPO/pulls" -f "title=$title" -f "head=$branch" -f base=main -F "body=@$dir/body.md" --jq .html_url
}

: "${GH_REPO:?}"
command=${1:?usage: dependency-fix.sh issue|close-done|retry-postgres|start|collect|check|publish|give-up}
shift
case $command in
  issue) : "${APP_TOKEN:?}"; for pr in "$@"; do create_issue "$pr"; done ;;
  close-done) close_done ;;
  retry-postgres) retry_postgres ;;
  start) start ;;
  collect) collect "$@" ;;
  check) check "$@" ;;
  publish) publish "$@" ;;
  give-up) give_up "$@" ;;
  *) echo "dependency-fix: unknown command $command" >&2; exit 2 ;;
esac

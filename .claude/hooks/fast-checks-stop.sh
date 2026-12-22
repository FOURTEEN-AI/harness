#!/usr/bin/env bash
# Stop hook of Claude Code: before the agent ends its turn, run the fast checks of CI on what changed
# (against origin/main, plus new files), so the agent fixes findings while it still has the context.
# These are the checks of the pre-commit hook (.githooks/pre-commit), with the same triggers:
#   Java        spotlessApply (fixes the format), compileJava (Error Prone, NullAway) and the fast tests
#               (domain, infrastructure, acceptance, architecture, EventStorming, configuration)
#   TypeScript  prettier --write (fixes the format), tsc --noEmit, ESLint and knip, the unit tests
#   both        the smell check of CI (.github/smells.sh), with the guides
#   text        typos, cspell (German files), Vale, markdownlint, Mermaid diagrams, the UI prose
#   config      OPA policies, actionlint, shellcheck, the premises of the n/a entries of the wheel
# The checks are independent of each other, so they run at the same time (the Gradle steps in one
# call, because parallel calls would only wait for each other's lock); the formatters that write
# files run first. A check that the pre-commit hook has passed on the same content does not run again,
# and the other way round (.githooks/passed-checks.sh). A finding goes to stderr with exit 2, so the agent keeps working. stop_hook_active
# (set when the agent continues because of this hook) ends the loop. A missing tool is skipped, CI
# checks anyway. Slow checks (mutation tests, image scan, links, CodeQL, DAST, performance) stay in CI,
# and gitleaks stays in pre-commit, because it reads the staged files.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
if jq -e '.stop_hook_active == true' > /dev/null 2>&1; then exit 0; fi
base="${SMELLS_BASE:-origin/main}"
changed="$({ git diff --name-only "$base" --; git ls-files --others --exclude-standard; } 2> /dev/null | sort -u)"
[ -n "$changed" ] || exit 0
# A deleted file cannot be read by the checks that take a list of files, but it still triggers the others.
existing=()
while IFS= read -r f; do [ -n "$f" ] && [ -e "$f" ] && existing+=("$f"); done <<< "$changed"
has() { grep -qE "$1" <<< "$changed"; }
in_frontend() { (cd frontend && "$@"); }

java=false ts=false
has '^(src/.*\.java|build\.gradle)$' && java=true
has '^frontend/(src/.*|[^/]*\.(js|json|ts|html))$' && ts=true

jobdir="$(mktemp -d)"
trap 'rm -rf "$jobdir"' EXIT
# shellcheck source=.githooks/passed-checks.sh
. .githooks/passed-checks.sh
passed_start
names=()
pids=()
early=()
proves=()
# job <name> <command...>: runs in the background with its own log; the log is reported when it fails.
# $entries, set before each job, are the names of the checks as the pre-commit hook has them.
entries=""
job() {
  local name="$1"
  passed "$entries" && return
  shift
  names+=("$name")
  proves+=("$entries")
  "$@" > "$jobdir/${#names[@]}.log" 2>&1 &
  pids+=($!)
}
missing() { echo "$1 is not installed, skipping; CI checks anyway."; }

# 1. The formatters that write files, before anything reads them.
if $ts && [ -x frontend/node_modules/.bin/prettier ]; then
  entries=prettier
  job "prettier --write (frontend format)" in_frontend pnpm run format
  if [ "${#pids[@]}" -gt 0 ]; then
    # A pid can be waited for once: its exit code is kept here for the report.
    wait "${pids[-1]}"
    early[${#pids[@]}-1]=$?
    pids[${#pids[@]}-1]=""
    passed_start # the state after the formatter
  fi
fi

# 2. Gradle: ONE call (format, compile with Error Prone and NullAway, the fast tests). The generated
# documents (domain model, EventStorming boards) are written to the working tree, as pre-commit does.
if $java || has '^(compose\.yaml|src/main/resources/application\.yml|src/test/resources/schemas/.*|eventstorming/.*)$'; then
  docs_inputs='(\.md|^frontend/package\.json|^(build|settings)\.gradle|^eventstorming/schema\.json|^src/test/java/de/fourteen/eventstorming/.*)$'
  run_gradle() {
    local args=(spotlessApply compileJava)
    if has '^(src/.*\.java|build\.gradle|compose\.yaml|src/main/resources/application\.yml|src/test/resources/schemas/.*|eventstorming/.*)$'; then
      args+=(test -q --tests 'de.fourteen.notes.*.domain.*' --tests 'de.fourteen.notes.*.infrastructure.*'
        --tests 'de.fourteen.notes.*.acceptance.*' --tests 'de.fourteen.architecture.*'
        --tests 'de.fourteen.eventstorming.*' --tests 'de.fourteen.notes.LoginConfigurationCheckTest'
        --tests 'de.fourteen.notes.ApplicationYamlTest' --tests 'de.fourteen.notes.ComposeFileTest')
      has "$docs_inputs" || args+=(-PskipDocsSnippets)
      args+=(--rerun)
    fi
    UPDATE_DOMAIN_MODEL=1 UPDATE_EVENTSTORMING_BOARD=1 ./gradlew "${args[@]}" -q
  }
  entries=$'gradle\ngradle-generators'
  has "$docs_inputs" && entries+=$'\ngradle-docs'
  job "Gradle (spotlessApply, compileJava with Error Prone and NullAway, fast tests)" run_gradle
fi

# 3. Frontend.
if $ts && [ -x frontend/node_modules/.bin/tsc ]; then
  entries=tsc
  job "tsc --noEmit" in_frontend node_modules/.bin/tsc --noEmit
  entries=eslint
  job "ESLint and knip" in_frontend pnpm run lint
  entries=frontend-tests
  job "frontend tests" in_frontend pnpm run test
fi

# 4. Smells (habit-hooks), as the `smells` job of CI.
if { $java || $ts; } && command -v habit-sensors > /dev/null && command -v jq > /dev/null; then
  run_smells() {
    local out
    out="$(mktemp -d)"
    if ! .github/smells.sh "$out" > /dev/null 2> "$out/err"; then
      cat "$out/enforced.md" "$out/err"
      rm -rf "$out"
      return 1
    fi
    rm -rf "$out"
  }
  entries=smells
  job "habit-hooks (the smells job of CI)" run_smells
fi

# 5. Text and configuration.
run_typos() {
  if command -v typos > /dev/null; then typos --format brief --force-exclude "${existing[@]}"; else missing typos; fi
}
# Without a file, typos would check the whole repository.
if [ "${#existing[@]}" -gt 0 ]; then
  entries="$(passed_entries typos "${existing[@]}")"
  job typos run_typos
fi
german=()
for f in "${existing[@]}"; do
  case "$f" in
    frontend/src/*.ts | frontend/src/*.tsx) german+=("${f#frontend/}") ;;
    src/test/java/de/fourteen/notes/*/acceptance/*) german+=("../$f") ;;
  esac
done
if [ "${#german[@]}" -gt 0 ] && [ -d frontend/node_modules/cspell ]; then
  entries="$(passed_entries cspell "${german[@]}")"
  job cspell in_frontend pnpm exec cspell --no-progress --no-summary "${german[@]}"
fi
if has '^(README\.md|CLAUDE\.md|\.claude/harness\.md|eventstorming/README\.md|\.claude/skills/.*\.md|\.vale\.ini|\.vale/)'; then
  run_vale() {
    if command -v vale > /dev/null; then vale --no-wrap README.md CLAUDE.md .claude/harness.md eventstorming/README.md .claude/skills; else missing vale; fi
  }
  entries=vale
  job vale run_vale
fi
if has '^(frontend/index\.html|frontend/src/[^/]*\.tsx|\.vale-ui\.ini|\.vale/styles/HarnessUi/|\.github/ui-prose\.sh)'; then
  run_ui_prose() {
    if command -v vale > /dev/null; then .github/ui-prose.sh; else missing vale; fi
  }
  entries=ui-prose
  job "UI prose (Vale)" run_ui_prose
fi
mapfile -t md < <(grep '\.md$' <<< "$(printf '%s\n' "${existing[@]}")")
if [ "${#md[@]}" -gt 0 ]; then
  entries=markdownlint
  [ -x frontend/node_modules/.bin/markdownlint-cli2 ] && job markdownlint frontend/node_modules/.bin/markdownlint-cli2
  entries="$(passed_entries diagrams "${md[@]}")"
  job diagrams .github/diagrams.sh "${md[@]}"
fi
if has '^(policy/|\.github/(workflows/|policy\.sh)|Dockerfile$|fly\.toml$)'; then
  run_policy() {
    if command -v conftest > /dev/null; then .github/policy.sh; else missing conftest; fi
  }
  entries=policy
  job "OPA policies" run_policy
fi
if has '^\.github/(workflows/|actionlint\.sh)'; then
  run_actionlint() {
    if command -v actionlint > /dev/null; then .github/actionlint.sh; else missing actionlint; fi
  }
  entries=actionlint
  job actionlint run_actionlint
fi
if has '(\.sh$|^\.githooks/|^\.shellcheckrc$)'; then
  run_shellcheck() {
    if command -v shellcheck > /dev/null; then .github/shellcheck.sh; else missing shellcheck; fi
  }
  entries=shellcheck
  job shellcheck run_shellcheck
fi
entries=na-premises
has '^(docs/Harness Wheel\.html|\.github/na-premises(\.test)?\.sh|settings\.gradle|build\.gradle|Dockerfile$|frontend/(package\.json|src/)|.*\.(c|cc|cpp|h|hpp|rs)$)' \
  && job "n/a premises of the wheel" .github/na-premises.sh

# Wait for all jobs; the report keeps the order in which they were started.
report="$jobdir/report"
: > "$report"
proven=""
for i in "${!pids[@]}"; do
  if [ -n "${pids[$i]}" ]; then wait "${pids[$i]}"; code=$?; else code="${early[$i]}"; fi
  if [ "$code" -ne 0 ]; then
    printf '### %s\n%s\n\n' "${names[$i]}" "$(cat "$jobdir/$((i + 1)).log")" >> "$report"
  elif passed_log "$jobdir/$((i + 1)).log"; then
    proven+="${proves[$i]}"$'\n'
  fi
done
passed_end "$proven"
if [ -s "$report" ]; then
  { echo "Checks of CI failed on the changed code. Fix them before you finish:"; echo; cat "$report"; } >&2
  exit 2
fi

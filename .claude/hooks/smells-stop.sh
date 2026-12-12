#!/usr/bin/env bash
# Stop hook of Claude Code: before the agent ends its turn, run the fast checks of CI on what changed
# (against origin/main, plus new files), so the agent fixes findings while it still has the context:
#   Java        spotlessApply (fixes the format), compileJava (Error Prone, NullAway)
#   TypeScript  prettier --write (fixes the format), tsc --noEmit, ESLint and knip
#   both        the smell check of CI (.github/smells.sh), with the guides
# A finding goes to stderr with exit 2, so the agent keeps working. stop_hook_active (set when the
# agent continues because of this hook) ends the loop. A missing tool is skipped, CI checks anyway.
# The slow checks (tests, image scan, links, CodeQL) stay in CI; pre-commit runs the fast tests.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
if jq -e '.stop_hook_active == true' > /dev/null 2>&1; then exit 0; fi
base="${SMELLS_BASE:-origin/main}"
changed="$({ git diff --name-only "$base" --; git ls-files --others --exclude-standard; } 2> /dev/null)"
java=false ts=false
grep -qE '^(src/.*\.java|build\.gradle)$' <<< "$changed" && java=true
grep -qE '^frontend/(src/.*|[^/]*\.(js|json|ts|html))$' <<< "$changed" && ts=true
{ $java || $ts; } || exit 0

report="$(mktemp)"
trap 'rm -f "$report"' EXIT
# check <name> <dir> <command...>: runs the command, adds its output to the report when it fails.
check() {
  local name="$1" dir="$2" log
  shift 2
  log="$(cd "$dir" && "$@" 2>&1)" || printf '### %s\n%s\n\n' "$name" "$log" >> "$report"
}

if $java; then
  check "spotlessApply (Java format)" . ./gradlew spotlessApply -q
  check "compileJava (Error Prone, NullAway)" . ./gradlew compileJava -q
fi
if $ts && [ -x frontend/node_modules/.bin/tsc ]; then
  check "prettier --write (frontend format)" frontend pnpm run format
  check "tsc --noEmit" frontend node_modules/.bin/tsc --noEmit
  check "ESLint and knip" frontend pnpm run lint
fi
if command -v habit-sensors > /dev/null && command -v jq > /dev/null; then
  out="$(mktemp -d)"
  .github/smells.sh "$out" > /dev/null 2> "$out/err"
  if [ "$?" -ne 0 ]; then
    { echo "### habit-hooks (the smells job of CI)"; cat "$out/enforced.md" "$out/err"; } >> "$report"
  fi
  rm -rf "$out"
fi

if [ -s "$report" ]; then
  { echo "Checks of CI failed on the changed code. Fix them before you finish:"; echo; cat "$report"; } >&2
  exit 2
fi

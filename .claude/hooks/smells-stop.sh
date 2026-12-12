#!/usr/bin/env bash
# Stop hook of Claude Code: before the agent ends its turn, run the smell check of CI
# (.github/smells.sh) when Java or TypeScript changed. Enforced smells go to stderr with exit 2, so the
# agent gets the guides and keeps working. Suggestions are not shown. stop_hook_active (set when the
# agent continues because of this hook) ends the loop. A missing tool is skipped, CI checks anyway.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
if jq -e '.stop_hook_active == true' > /dev/null 2>&1; then exit 0; fi
command -v habit-sensors > /dev/null && command -v jq > /dev/null || exit 0
base="${SMELLS_BASE:-origin/main}"
{ git diff --name-only "$base" --; git ls-files --others --exclude-standard; } 2> /dev/null \
  | grep -qE '\.(java|tsx?)$' || exit 0
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
.github/smells.sh "$out" > /dev/null 2> "$out/err"
code=$?
if [ "$code" -eq 0 ]; then exit 0; fi
{
  echo "habit-hooks found problems in the changed code (as the smells job of CI would). Fix them before you finish:"
  cat "$out/enforced.md" "$out/err"
} >&2
exit 2

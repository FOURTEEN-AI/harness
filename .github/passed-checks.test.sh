#!/usr/bin/env bash
# Test of .githooks/passed-checks.sh through the two hooks that use it, in a throwaway repository with a fake
# `typos` that counts its runs: the same content is checked once, by the hook that comes first.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
unset SMELLS_BASE
failed=0

mkdir "$T/bin" "$T/work"
cat > "$T/bin/typos" <<'TYPOS'
#!/usr/bin/env bash
echo x >> "$COUNT"
[ -z "${TOUCH:-}" ] || echo changed >> "$TOUCH"
! grep -q WRONG a.txt
TYPOS
printf '#!/bin/sh\nexit 0\n' > "$T/bin/gitleaks"
chmod +x "$T/bin/"*
export COUNT="$T/count" PATH="$T/bin:$PATH"

cd "$T/work" || exit 1
git init -q -b main
mkdir -p .claude; cp -R "$root/.githooks" .; cp -R "$root/.claude/hooks" .claude/
echo one > a.txt
git add -A; git commit -q -m start
git update-ref refs/remotes/origin/main HEAD
git config core.hooksPath .githooks

stop() { echo '{}' | CLAUDE_PROJECT_DIR="$T/work" .claude/hooks/fast-checks-stop.sh > "$T/log" 2>&1; }
commit() { git add -A; git commit -q -m x > "$T/log" 2>&1; }
expect() {  # expect <name> <runs of typos> <exit code> <exit code expected>
  local runs; runs=$(wc -l < "$COUNT")
  if [ "$runs" = "$2" ] && [ "$3" = "$4" ]; then echo "ok   $1"; else echo "FAIL $1: $runs runs, exit $3"; cat "$T/log"; failed=1; fi
  : > "$COUNT"
}
: > "$COUNT"

echo two > a.txt; stop; expect "the stop hook checks a change" 1 $? 0
commit; expect "the commit of the same content does not check again" 0 $? 0
stop; expect "nor does the stop hook after it" 0 $? 0
echo three > a.txt; commit; expect "a commit without the stop hook checks" 1 $? 0
stop; expect "the stop hook relies on the commit" 0 $? 0
echo four > a.txt; stop; echo five > a.txt; commit; expect "changed content is checked again" 2 $? 0
echo six > a.txt; stop; echo new > b.txt; commit; expect "a new file counts as a change" 2 $? 0
echo WRONG > a.txt; stop; expect "a finding fails the stop hook" 1 $? 2
commit; expect "and is no pass for the commit" 1 $? 1
echo seven > a.txt; TOUCH=a.txt stop; expect "a file that changes during the check" 1 $? 0
git checkout -q a.txt; echo seven > a.txt; commit; expect "is no pass for the content before" 1 $? 0
echo eight > a.txt; PATH=/usr/bin:/bin stop; expect "a missing tool is skipped" 0 $? 0
commit; expect "and is no pass" 1 $? 0
exit "$failed"

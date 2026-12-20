#!/usr/bin/env bash
# Test of the first check of .githooks/pre-push in a throwaway repository: a push passes after a
# rebase (the old commits on origin have equivalents), is refused when origin has a commit that
# you do not have, and passes then with ALLOW_REWRITE=1. The WebKit check is off (no frontend file
# changes in the test). The harness integrity check of the hook is tested at the end.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t

failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

git init -q --bare "$T/origin.git"
git clone -q "$T/origin.git" "$T/work" 2> /dev/null
cd "$T/work" || exit 1
git checkout -q -b main
echo 1 > a; git add a; git commit -q -m a
git push -q origin main 2> /dev/null
git checkout -q -b feature
echo f > f; git add f; git commit -q -m feature
git push -q origin feature 2> /dev/null

hook() { git rev-parse HEAD | sed "s|^|refs/heads/feature |; s|$| refs/heads/feature $(git rev-parse origin/feature)|" | "$root/.githooks/pre-push" > "$T/out" 2>&1; }

# main moves on, feature is rebased onto it
git checkout -q main; echo 2 > b; git add b; git commit -q -m b; git push -q origin main 2> /dev/null
git checkout -q feature; git rebase -q main
name="a rebase of your own commits passes"
hook && check "$name" ok || { cat "$T/out"; check "$name" fail; }

# another session pushes a commit to origin/feature
git clone -q "$T/origin.git" "$T/other" 2> /dev/null
git -C "$T/other" checkout -q feature
echo x > "$T/other/x"; git -C "$T/other" add x; git -C "$T/other" commit -q -m other
git -C "$T/other" push -q origin feature -f 2> /dev/null
name="a commit of origin that you do not have is refused"
hook; [ $? -ne 0 ] && grep -q "you do not have" "$T/out" && check "$name" ok || { cat "$T/out"; check "$name" fail; }

name="ALLOW_REWRITE=1 lets it pass"
ALLOW_REWRITE=1 hook && check "$name" ok || { cat "$T/out"; check "$name" fail; }

# The harness integrity check comes from origin/main: a push that removes a line of a gate is
# refused, and passes when a commit declares it.
git checkout -q main
mkdir -p .github; cp "$root/.github/harness-integrity.sh" .github/; printf 'a\nb\n' > build.gradle
git add -A; git commit -q -m "gate"; git push -q origin main 2> /dev/null
git checkout -q -b gate-change
printf 'a\n' > build.gradle; git commit -q -am "weaken"
hook_gate() { git rev-parse HEAD | sed "s|^|refs/heads/gate-change |; s|$| refs/heads/gate-change 0000000000000000000000000000000000000000|" | "$root/.githooks/pre-push" > "$T/out" 2>&1; }
name="a removed line of a gate is refused"
hook_gate; [ $? -ne 0 ] && grep -q "build.gradle: removed line" "$T/out" && check "$name" ok || { cat "$T/out"; check "$name" fail; }
git commit -q --allow-empty -m "why" -m "Harness-Change: not needed any more"
name="a declared change passes"
hook_gate && check "$name" ok || { cat "$T/out"; check "$name" fail; }

exit $failed

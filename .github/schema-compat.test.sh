#!/usr/bin/env bash
# Test of the cases of .github/schema-compat.sh that need no build: nothing to check when the
# branch changes no migration or when the base has none yet (also with an untracked migration), and
# exit 2 without a base. The run of the tests of the base is tried by hand (see the script).
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
script="$root/.github/schema-compat.sh"
expect() {
  local name=$1 want=$2 text=${3:-}
  SCHEMA_COMPAT_BASE=main "$script" > "$T/out" 2>&1; local code=$?
  if [ "$code" -eq "$want" ] && { [ -z "$text" ] || grep -qF -- "$text" "$T/out"; }; then check "$name" ok
  else check "$name" no; cat "$T/out"; fi
}
mig=src/main/resources/de/fourteen/notizen/migration
git init -q -b main "$T/r"
cd "$T/r" || exit 1
mkdir -p "$mig"
echo base > README.md
git add -A && git commit -q -m base

git checkout -q -b same
expect "a branch without a migration has nothing to check" 0 "changes no migration"

git checkout -q -b first-migrations
echo 'create table note (id bigint);' > "$mig/V20261221_01__notizen.sql"
expect "an untracked new migration, base without migrations, is nothing to check" 0 "has no migrations yet"
git add -A && git commit -q -m "add"
expect "a committed first migration, base without migrations, is nothing to check" 0 "has no migrations yet"

git checkout -q main && git merge -q first-migrations
git checkout -q -b more
echo README2 >> README.md; git add -A; git commit -q -m docs
expect "a branch that changes only other files has nothing to check" 0 "changes no migration"

SCHEMA_COMPAT_BASE=nope "$script" > "$T/out" 2>&1; code=$?
if [ "$code" -eq 2 ] && grep -q "no base" "$T/out"; then check "a missing base is exit 2" ok; else check "a missing base is exit 2" no; fi
exit "$failed"

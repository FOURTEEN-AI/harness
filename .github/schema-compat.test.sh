#!/usr/bin/env bash
# Test of the cases of .github/schema-compat.sh that need no build: nothing to check when the
# branch changes no migration or when the base has none yet (also with an untracked migration), a
# new migration that is not newer than every one of the base fails, and exit 2 without a base. The run of the tests of the base is tried by hand (see the script).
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
mig=src/main/resources/de/fourteen/notes/notizen/migration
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

git checkout -q main
echo 'alter table note add column a text;' > "$mig/V20261225_01__a.sql"; git add -A; git commit -q -m later
git checkout -q -b older more
echo 'alter table note add column b text;' > "$mig/V20261224_01__b.sql"
expect "an untracked migration older than the newest of the base fails" 1 "V20261224_01__b.sql (V20261224_01, the base has V20261225_01)"
git add -A && git commit -q -m older
expect "a committed migration older than the newest of the base fails" 1 "Rename them to a version after V20261225_01"
git checkout -q -b same-version main
mkdir -p src/main/resources/de/fourteen/notes/erinnerungen/migration
echo 'create table c (id bigint);' > src/main/resources/de/fourteen/notes/erinnerungen/migration/V20261225_01__c.sql
expect "a migration with the version of the newest of the base fails" 1 "V20261225_01__c.sql"

SCHEMA_COMPAT_BASE=nope "$script" > "$T/out" 2>&1; code=$?
if [ "$code" -eq 2 ] && grep -q "no base" "$T/out"; then check "a missing base is exit 2" ok; else check "a missing base is exit 2" no; fi
exit "$failed"

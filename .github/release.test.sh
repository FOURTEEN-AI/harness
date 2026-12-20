#!/usr/bin/env bash
# Test of .github/release.sh in a throwaway repository.
set -uo pipefail
script=$(cd "$(dirname "$0")" && pwd)/release.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
cd "$T" && git init -q -b main

failed=0
expect() { # name, expected, actual
  if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$3'"; failed=1; fi
}
commit() { git commit -q --allow-empty -m "$1"; }

commit "feat: first"
expect "no tag: first release" "0.1.0" "$("$script" next)"
git tag v1.2.3

commit "docs: words"; commit "test: more"
expect "docs and test: no release" "" "$("$script" next)"
commit "fix(api): a bug"
expect "fix: patch" "1.2.4" "$("$script" next)"
commit "feat(ui): a feature"
expect "feat: minor, resets patch" "1.3.0" "$("$script" next)"
commit "refactor!: rename"
expect "bang: major, resets minor and patch" "2.0.0" "$("$script" next)"

git tag v2.0.0
commit "$(printf 'fix: x\n\nBREAKING CHANGE: the api changes')"
expect "BREAKING CHANGE in the body: major" "3.0.0" "$("$script" next)"
git tag v3.0.0
commit "Merge pull request #1 from x/y"
commit "not conventional"
expect "other subjects: no release" "" "$("$script" next)"
commit "perf: faster"
expect "perf: patch" "3.0.1" "$("$script" next)"
expect "rev before the commit: no release" "" "$("$script" next HEAD~1)"

"$script" lint v3.0.0..HEAD 2> /dev/null; expect "lint finds the bad subject" 1 $?
"$script" lint v3.0.0..HEAD~3 2> /dev/null; expect "lint: bad subject out of range" 0 $?
commit "Fix: capital"
"$script" lint HEAD~1..HEAD 2> /dev/null; expect "lint: type is lower case" 1 $?

exit "$failed"

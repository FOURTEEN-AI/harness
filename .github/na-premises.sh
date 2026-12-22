#!/usr/bin/env bash
# Checks that every entry of the Harness Wheel marked n/a (data-na) still holds. An n/a is
# a decision that rests on facts about the project ("one consumer, one provider, one jar"); when a
# fact changes, the decision has to be made again. Each n/a entry has its premises below, as a
# function named like its data-id. An n/a entry without a function fails: a new n/a comes with the
# check of its reason. A function prints one line per broken premise and returns 1.
#   na-premises.sh        checks the wheel of the repository (NA_ROOT overrides the root, for the test)
# Exit status 0: every n/a still holds. Fix a finding by deciding again: untick the n/a in the wheel
# (and add the check), or change the premise here together with the reason in the wheel entry.
set -uo pipefail
root="${NA_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
cd "$root" || exit 1
wheel="docs/Harness Wheel.html"

files() { git ls-files "$@"; }

# Contract tests: one consumer and one provider that are deployed together.
contract-tests() {
  local bad=0 f
  # One Gradle project, one Node package: no second provider, no second consumer.
  if grep -qE '^[[:space:]]*include' settings.gradle; then
    echo "contract-tests: settings.gradle includes a subproject, so there may be a second provider"; bad=1
  fi
  f=$(files '*package.json' | grep -v '^frontend/package\.json$')
  if [ -n "$f" ]; then echo "contract-tests: another Node package, so there may be a second consumer: $f"; bad=1; fi
  # One deployable: one Dockerfile, which copies the jar and nothing else. infra/postgres/Dockerfile
  # is no deployable: it is the one place of the PostgreSQL image (a FROM line). Neither are
  # the images of the DAST and the IAST scan (.github/dast, .github/iast), which run only in CI.
  f=$(files '*Dockerfile*' | grep -vxE '(infra/postgres|\.github/dast|\.github/iast)/Dockerfile')
  if [ "$f" != "Dockerfile" ]; then echo "contract-tests: more than the one Dockerfile: $f"; bad=1; fi
  if [ "$(grep -cE '^COPY ' Dockerfile)" -ne 1 ] || ! grep -qE '^COPY build/libs/notes\.jar ' Dockerfile; then
    echo "contract-tests: the Dockerfile copies more than build/libs/notes.jar"; bad=1
  fi
  # The frontend is built into that jar.
  if ! grep -qF "processResources'){from(tasks.named('frontendBuild')){into'static'" <(tr -d '\n\t ' < build.gradle); then
    echo "contract-tests: build.gradle no longer puts the frontend build into the jar (processResources, static)"; bad=1
  fi
  # Only the frontend calls the API.
  f=$(git grep -lE "['\"\`]/api/" -- . ':!frontend' ':!src' ':!docs' ':!*.md' ':!*.yaml' ':!*.yml' ':!*.json' ':!.github' ':!.claude')
  if [ -n "$f" ]; then echo "contract-tests: another file calls /api/: $f"; bad=1; fi
  return "$bad"
}

# Symbolic execution: KLEE works on LLVM bitcode, in practice C and C++ (Rust only experimentally);
# this project is Java and TypeScript.
symbolic-execution() {
  local f
  f=$(files '*.c' '*.cc' '*.cpp' '*.cxx' '*.h' '*.hpp' '*.rs' | head -5)
  if [ -n "$f" ]; then echo "symbolic-execution: C, C++ or Rust files now exist, KLEE could apply: $f"; return 1; fi
  if [ -z "$(files '*.java')" ] || [ -z "$(files 'frontend/src/*.ts' 'frontend/src/*.tsx')" ]; then
    echo "symbolic-execution: the project is no longer Java plus TypeScript, so the reason in the wheel is out of date"; return 1
  fi
}

failed=0
ids=$(grep -oE '<li [^>]*data-id="[^"]+"[^>]*>' "$wheel" | grep -E ' data-na[ >]' | sed -E 's/.*data-id="([^"]+)".*/\1/')
[ -n "$ids" ] || { echo "na-premises: no n/a entry found in $wheel, is the format changed?" >&2; exit 1; }
for id in $ids; do
  if [ "$(type -t "$id")" = function ]; then
    if "$id"; then echo "ok   $id"; else echo "FAIL $id: decide again (see the header of .github/na-premises.sh)"; failed=1; fi
  else
    echo "FAIL $id: marked n/a but .github/na-premises.sh has no premises for it"; failed=1
  fi
done
exit "$failed"

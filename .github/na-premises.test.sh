#!/usr/bin/env bash
# Test of .github/na-premises.sh in a throwaway repository: it passes when the premises of every
# n/a entry hold, and each broken premise (a subproject, a second Node package, a second COPY in the
# Dockerfile, a frontend that is not in the jar, another caller of /api/, C code, an n/a entry
# without premises) makes it fail with the finding.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

fixture() {
  rm -rf "$T/r"; mkdir -p "$T/r/docs" "$T/r/frontend/src" "$T/r/src/main/java"
  cd "$T/r" || exit 1
  git init -q
  {
    echo '<li data-id="contract-tests" data-na><input type="checkbox" disabled></li>'
    echo '<li data-id="symbolic-execution" data-na><input type="checkbox" disabled></li>'
  } > "docs/Harness Wheel.html"
  echo "rootProject.name = 'notes'" > settings.gradle
  printf "tasks.named('processResources') {\n\tfrom(tasks.named('frontendBuild')) {\n\t\tinto 'static'\n\t}\n}\n" > build.gradle
  printf 'FROM x\nCOPY build/libs/notes.jar app.jar\n' > Dockerfile
  echo '{}' > frontend/package.json
  echo "fetch('/api/notes')" > frontend/src/App.tsx
  echo 'class A {}' > src/main/java/A.java
  git add -A
}
run() { NA_ROOT="$T/r" "$root/.github/na-premises.sh" 2>&1; }
# expect NAME 0|1 [text]: runs the script in the fixture, compares the status and the output
expect() {
  local name=$1 want=$2 text=${3:-} out code
  out=$(run); code=$?
  if [ "$code" -eq "$want" ] && { [ -z "$text" ] || grep -qF "$text" <<< "$out"; }; then check "$name" ok
  else check "$name" no; echo "$out"; fi
}
change() { git add -A; }

fixture; expect "all premises hold" 0
fixture; echo "include 'api'" >> settings.gradle; change; expect "subproject" 1 "includes a subproject"
fixture; echo '{}' > other.package.json; mkdir x; echo '{}' > x/package.json; change; expect "second Node package" 1 "another Node package"
fixture; echo 'COPY other /x' >> Dockerfile; change; expect "second COPY" 1 "copies more than"
fixture; echo 'FROM y' > Dockerfile.worker; change; expect "second Dockerfile" 1 "more than the one Dockerfile"
fixture; mkdir -p .github/dast .github/iast infra/postgres; echo 'FROM y' | tee .github/dast/Dockerfile .github/iast/Dockerfile > infra/postgres/Dockerfile; change
expect "Dockerfiles that are not deployed" 0
fixture; echo '' > build.gradle; change; expect "frontend not in the jar" 1 "no longer puts the frontend"
fixture; echo "fetch('/api/notes')" > mobile.js; change; expect "another caller of /api/" 1 "another file calls /api/"
fixture; echo 'int main(){}' > main.c; change; expect "C code" 1 "C, C++ or Rust"
fixture; rm src/main/java/A.java; git rm -q --cached src/main/java/A.java; expect "no Java" 1 "no longer Java plus TypeScript"
fixture; echo '<li data-id="new-check" data-na></li>' >> "docs/Harness Wheel.html"; change
expect "n/a without premises" 1 "has no premises for it"
fixture; echo > "docs/Harness Wheel.html"; change; expect "no n/a entry at all" 1 "no n/a entry found"
exit "$failed"

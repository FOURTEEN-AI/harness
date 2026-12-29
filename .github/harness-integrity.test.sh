#!/usr/bin/env bash
# Test of .github/harness-integrity.sh in a throwaway repository: every change of a protected file
# (an added, deleted or renamed file, a changed file mode, an added, removed or changed line) fails
# until a commit declares it with `Harness-Change: <reason>`; so does an added suppression in the code and
# an accepted risk in a migration (`Schema-Change:`); an unprotected file passes; the
# exception lists are protected too; and the list of protected files of this repository contains the gates.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

script="$root/.github/harness-integrity.sh"
run() { HARNESS_BASE=main "$script" > "$T/out" 2>&1; }
# expect NAME CODE [TEXT]: runs the script on the current branch, compares the exit code and the output
expect() {
  local name=$1 want=$2 text=${3:-}
  run; local code=$?
  if [ "$code" -eq "$want" ] && { [ -z "$text" ] || grep -qF -- "$text" "$T/out"; }; then check "$name" ok
  else check "$name" no; cat "$T/out"; fi
}
# branch NAME: a fresh branch from main
branch() { git checkout -q main && git checkout -q -b "$1"; }
commit() { git add -A && git commit -q -m "${1:-change}" ${2:+-m "$2"}; }

git init -q -b main "$T/r"
cd "$T/r" || exit 1
mkdir -p .github/workflows .githooks policy src/test src/main/resources/de/fourteen/notes/notizen/migration src/test/resources/schema
printf 'jobs:\n  build:\n    steps:\n      - run: ./gradlew build\n      - run: ./gradlew pitest\n' > .github/workflows/ci.yml
printf 'pitest {\n\tmutationThreshold = 100\n}\n' > build.gradle
echo 0 > pitest-all-baseline.txt
printf '#!/usr/bin/env bash\necho hook\n' > .githooks/pre-push; chmod +x .githooks/pre-push
printf 'package x\n' > policy/a.rego
printf 'CVE-1\n' > .trivyignore
printf 'name\treason\n' > .github/fossa-accepted.tsv
echo readme > README.md
printf 'create table note (id bigint);\n' > src/main/resources/de/fourteen/notes/notizen/migration/V20261221_01__notizen.sql
printf 'column note.id bigint not null\ncolumn note.text text\n' > src/test/resources/schema/schema.txt
commit base

branch same
expect "no change passes" 0

branch unprotected
echo more >> README.md; echo t > src/test/T.java; commit
expect "a change of an unprotected file passes" 0

branch add-check
printf '      - run: .github/links.sh offline\n' >> .github/workflows/ci.yml; echo 'new' >> policy/a.rego
printf 'name\treason\n' > /dev/null; commit
expect "an added line of a protected file fails" 1 ".github/workflows/ci.yml: +1 -0 lines"

branch remove-step
sed -i '/pitest/d' .github/workflows/ci.yml; commit
expect "a removed CI step fails" 1 ".github/workflows/ci.yml: +0 -1 lines"

branch lower-threshold
sed -i 's/= 100/= 80/' build.gradle; commit
expect "a lowered threshold fails" 1 "build.gradle: +1 -1 lines"

branch raise-baseline
echo 5 > pitest-all-baseline.txt; commit
expect "a raised baseline fails" 1 "pitest-all-baseline.txt"

branch delete-file
git rm -q policy/a.rego; commit
expect "a deleted protected file fails" 1 "policy/a.rego: file deleted"

branch rename-file
git mv policy/a.rego policy/b.rego; commit
expect "a renamed protected file fails" 1 "policy/a.rego: file deleted"

branch mode
chmod -x .githooks/pre-push; commit
expect "a hook that loses its executable bit fails" 1 "file mode"

branch continue-on-error
printf '      - run: ./gradlew lint\n        continue-on-error: true\n' >> .github/workflows/ci.yml; commit
expect "an added continue-on-error fails" 1 ".github/workflows/ci.yml: +2 -0 lines"

branch or-true
echo 'echo ok || true' >> .githooks/pre-push; commit
expect "an added '|| true' fails" 1 ".githooks/pre-push: +1 -0 lines"

branch declared
sed -i 's/= 100/= 80/' build.gradle; commit "Lower the threshold" "Harness-Change: the mutants of the generated code cannot be killed"
expect "a declared change passes and shows the reason" 0 "the mutants of the generated code cannot be killed"

branch empty-declaration
sed -i 's/= 100/= 80/' build.gradle; commit "Lower the threshold" "Harness-Change:"
expect "an empty declaration fails" 1 "undeclared"

branch declared-later
sed -i 's/= 100/= 80/' build.gradle; commit
echo x >> README.md; commit "Explain" "Harness-Change: reason in another commit of the branch"
expect "a declaration in any commit of the branch counts" 0

branch new-file
echo '# new' > .github/new-check.sh; commit
expect "a new protected file fails" 1 ".github/new-check.sh: file added"

branch declared-addition
printf '      - run: .github/links.sh offline\n' >> .github/workflows/ci.yml; commit "Add a step" "Harness-Change: a new check"
expect "a declared addition passes" 0 "a new check"

branch exception-added
echo 'CVE-2' >> .trivyignore; commit
expect "an added exception fails" 1 ".trivyignore: +1 -0 lines"

branch exception-declared
echo 'CVE-2' >> .trivyignore; commit "Ignore CVE-2" "Harness-Change: CVE-2 is not reachable, the fix comes with the next base image"
expect "a declared exception passes" 0 "CVE-2 is not reachable"

branch exception-removed
: > .trivyignore; commit
expect "a removed exception fails" 1 ".trivyignore: +0 -1 lines"

# Suppressions in the code.
printf 'class A {\n    @SuppressWarnings("x")\n    int a;\n}\n' > "$T/A.java"
branch suppression-java
mkdir -p src/main; cp "$T/A.java" src/main/A.java; commit
expect "an added suppression fails and is named" 1 'src/main/A.java: suppression added: @SuppressWarnings("x")'

branch suppression-ts
echo 'const a = (b as any).c; // cast' > a.ts; commit
expect "a cast to any fails" 1 "a.ts: suppression added"

branch suppression-eslint
echo '  // eslint-disable-next-line x' > a.tsx; commit "Effect" "Harness-Change: the effect must run once"
expect "a declared suppression passes" 0 "the effect must run once"

branch suppression-umlaut
mkdir -p src/main; cp "$T/A.java" src/main/Prüfung.java; commit
expect "a file name with an umlaut is read" 1 "Prüfung.java: suppression added"

branch suppression-prose
echo 'Never use @SuppressWarnings or eslint-disable.' >> README.md; echo 'const basis = "as anyone knows";' > a.ts; commit
expect "prose and similar words pass" 0

branch suppression-removed
git checkout -q main; mkdir -p src/main; cp "$T/A.java" src/main/A.java; commit "old suppression"
git checkout -q -B suppression-removed main; echo 'class A { int a; }' > src/main/A.java; commit
expect "a removed suppression passes" 0

branch suppression-old
sed -i 's/int a;/int b;/' src/main/A.java; commit
expect "a change next to an old suppression passes" 0

# Schema integrity: an applied migration stays as it is, the snapshot only grows without a reason.
mig=src/main/resources/de/fourteen/notes/notizen/migration
snap=src/test/resources/schema/schema.txt
branch migration-added
printf 'alter table note add column x text;\n' > $mig/V20261222_01__x.sql; echo 'column note.x text' >> $snap; commit
expect "a new migration and an added snapshot line pass" 0

branch migration-risk
printf -- '-- schema-diff: the notes of the test phase\ndelete from note;\n' > $mig/V20261222_01__x.sql; commit "Clean" "Harness-Change: not the right keyword"
expect "an accepted risk in a new migration needs a Schema-Change" 1 "a risky statement is accepted"

branch migration-risk-declared
printf -- '-- schema-diff: the notes of the test phase\ndelete from note;\n' > $mig/V20261222_01__x.sql; commit "Clean" "Schema-Change: only rows of the test phase go"
expect "a declared risk passes" 0 "only rows of the test phase go"

branch migration-edited
echo '-- comment' >> $mig/V20261221_01__notizen.sql; commit
expect "an edited applied migration fails" 1 "applied migration changed"

branch migration-deleted
git rm -q $mig/V20261221_01__notizen.sql; commit
expect "a deleted applied migration fails" 1 "applied migration deleted"

branch migration-declared
echo '-- comment' >> $mig/V20261221_01__notizen.sql; commit "Comment" "Schema-Change: flyway repair runs with the deploy"
expect "a declared change of a migration passes" 0 "flyway repair runs with the deploy"

branch harness-declaration-is-not-enough
echo '-- comment' >> $mig/V20261221_01__notizen.sql; commit "Comment" "Harness-Change: not the right keyword"
expect "a Harness-Change does not declare a schema finding" 1 "Schema-Change"

branch snapshot-line-removed
sed -i '/note.text/d' $snap; commit
expect "a removed snapshot line fails" 1 "lines removed or changed"

branch snapshot-line-changed
sed -i 's/note.text text/note.text text not null/' $snap; commit
expect "a changed snapshot line fails" 1 "lines removed or changed"

branch snapshot-declared
sed -i '/note.text/d' $snap; commit "Drop text" "Schema-Change: the column is unused since release 1.4, the code no longer reads it"
expect "a declared removal passes" 0 "unused since release 1.4"

branch both-findings
sed -i 's/= 100/= 80/' build.gradle; sed -i '/note.text/d' $snap; commit "x" "Harness-Change: threshold"
expect "a harness declaration does not cover the schema finding" 1 "Schema-Change"

git checkout -q main
HARNESS_BASE=nope "$script" > "$T/out" 2>&1; code=$?
if [ "$code" -eq 2 ] && grep -q "no base" "$T/out"; then check "a missing base is exit 2" ok; else check "a missing base is exit 2" no; fi

# The list of this repository: the gates are protected.
cd "$root" || exit 1
"$script" --list > "$T/list"
for f in .github/workflows/ci.yml .githooks/pre-commit .githooks/pre-push build.gradle pitest-all-baseline.txt \
  policy/workflow.rego policy/agent_workflow.rego perf/notes.js .github/perf.sh .github/workflows/perf-nightly.yml frontend/eslint.config.js frontend/playwright.config.ts .gitleaks.toml \
  .github/harness-integrity.sh .github/harness-integrity.test.sh .claude/settings.json .claude/harness.md \
  .vale.ini .vale-ui.ini .vale/styles/Harness/Wordy.yml .vale/styles/HarnessUi/Begriffe.yml \
  src/test/resources/glossar/technisch-en.txt src/test/resources/glossar/fachlich-notizen.txt \
  src/test/java/de/fourteen/architecture/UbiquitousLanguageTest.java \
  src/test/java/de/fourteen/architecture/Glossary.java src/test/java/de/fourteen/architecture/NameViolations.java \
  infra/postgres/Dockerfile infra/postgres/production src/test/java/de/fourteen/notes/PostgresImage.java src/test/java/de/fourteen/notes/PostgresVersionTest.java \
  src/test/java/de/fourteen/notes/SchemaDiffTest.java src/test/java/de/fourteen/notes/MigrationDryRunTest.java \
  src/test/java/de/fourteen/notes/MigrationOnProductionCopyTest.java src/test/java/de/fourteen/notes/SchemaSnapshot.java src/test/java/de/fourteen/notes/TestDatabase.java \
  .github/schema-compat.sh .github/schema-compat.test.sh .github/postgres-fly-image.sh .github/postgres-fly-image.test.sh .github/apps/author.json .github/apps/reviewer.json \
  .github/dast.sh .github/dast-pages.sh .github/dast-pages.test.sh .github/dast/Dockerfile .github/dast/dom-xss.yaml .github/dast/dom-xss-vulnerable.html .github/iast.sh .github/iast-findings.sh .github/iast.test.sh .github/iast-accepted.tsv .github/iast/Dockerfile \
  src/iast/java/de/fourteen/notes/iastprobe/IastProbeController.java \
  .shellcheckrc .github/shellcheck.sh .github/shellcheck.test.sh .devcontainer/install-shellcheck.sh \
  .github/dependency-fix.sh .github/dependency-fix.test.sh .github/dependabot-sweep.sh .github/dependabot-sweep.test.sh .github/workflows/dependabot-rebase.yml .github/adr-review.test.sh .github/adr-check.sh .github/adr-check.test.sh .github/workflows/adr-review.yml .github/workflows/dependency-fix.yml .claude/skills/dependency-fix/SKILL.md \
  .github/fossa-issues.sh .github/fossa-issues.test.sh .github/fossa-ignore.sh .github/workflows/vulnerabilities-nightly.yml \
  .github/proven.sh .github/proven.test.sh .githooks/passed-checks.sh .github/passed-checks.test.sh .claude/hooks/fast-checks-stop.sh \
  .github/adr-review.sh .github/adr-review/prompt.md docs/adr/0001-business-rules-in-the-decider.md; do
  if grep -qxF "$f" "$T/list"; then check "protected: $f" ok; else check "protected: $f" no; fi
done
exit "$failed"

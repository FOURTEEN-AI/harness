#!/usr/bin/env bash
# Harness integrity: a change of the harness itself is never silent. The files that make up the
# gates (CI, hooks, policies, check configuration, thresholds, baselines, the check configuration of
# habit-hooks and Conftest, the rules of Vale, the glossaries of the ubiquitous language and the test that reads them, the skill of the agent that
# runs without a human) are listed in $protected. Against `origin/main` (override with
# HARNESS_BASE) every change of such a file is a finding: an added, deleted or renamed file, a
# changed file mode, an added, removed or changed line. Whether a change loosens a gate is not
# decided here (an added `exclude` or `if:` can do that as well as a removed step); the reviewer
# decides. A finding passes when a commit of the branch declares it: a line
# `Harness-Change: <reason>` in its message. The declaration and the list of findings are shown in
# the job summary and are checked in the review. The exception lists (accepted findings, ignored
# CVEs) are protected files like the others: an exception stays possible, with a declaration.
#
# The script and its list of files come from `main` in CI (ci.yml, job `harness-integrity`) and in
# the pre-push hook, so a branch cannot shorten the list or weaken the rules; a change to them
# applies once it is merged. Dependabot's pull requests are not checked (they bump versions in
# these files).
#
# Usage: harness-integrity.sh          check the current branch against the base
#        harness-integrity.sh --list   print the protected files of the working tree
# A suppression in any other file of code (an added line with @SuppressWarnings, eslint-disable, ...)
# loosens a gate at one place and is a finding too. A line that only moves counts as added.
# Schema integrity (migrations, schema snapshot, accepted risks in a migration) is checked the same way, declared with `Schema-Change: <reason>`.
# Exit 0: nothing found, or every finding is declared. 1: an undeclared finding. 2: no base.
set -uo pipefail

protected='^(\.github/(workflows/[^/]+|apps/[^/]+|(dast|iast)/[^/]+|[^/]+\.(sh|tsv|yml))|\.githooks/[^/]+|\.shellcheckrc|\.claude/(settings\.json|harness\.md|hooks/[^/]+|skills/dependency-fix/.+)|\.github/adr-review/prompt\.md|docs/adr/[0-9].+|\.devcontainer/.+|policy/[^/]+|perf/.+|src/iast/.+|build\.gradle|settings\.gradle|pitest-all-baseline\.txt|_typos\.toml|\.gitleaks\.toml|\.lychee\.toml|\.markdownlint(-cli2)?\.jsonc|\.spectral\.yaml|\.trivyignore|\.fossa\.yml|\.habit-hooks/config\.toml|\.vale(-ui)?\.ini|\.vale/.+|src/test/resources/glossar/.+|src/test/java/de/fourteen/architecture/(UbiquitousLanguageTest|Glossary|NameViolations)\.java|infra/postgres/.+|src/test/java/de/fourteen/notes/(PostgresImage|PostgresVersionTest|SchemaDiffTest|MigrationDryRunTest|MigrationOnProductionCopyTest|SchemaSnapshot|TestDatabase)\.java|frontend/(\.habit-hooks/config\.toml|eslint\.config\.js|playwright\.config\.ts|vite\.config\.ts|tsconfig\.json|knip\.json|cspell\.json|\.prettierrc\.json))$'
root="$(git rev-parse --show-toplevel)"
cd "$root" || exit 2

if [ "${1:-}" = "--list" ]; then
  git ls-files --cached --others --exclude-standard | grep -E "$protected"
  exit 0
fi

base="${HARNESS_BASE:-origin/main}"
if ! git rev-parse --verify -q "$base^{commit}" > /dev/null; then
  echo "harness-integrity: no base $base to compare with (git fetch origin main)" >&2
  exit 2
fi

findings=()
# --raw: ":<old mode> <new mode> <old sha> <new sha> <status>\t<path>"; --no-renames: a rename is a
# deletion plus an addition.
while IFS=$'\t' read -r meta path; do
  [ -n "$path" ] || continue
  [[ $path =~ $protected ]] || continue
  read -r old_mode new_mode _ _ status <<< "${meta#:}"
  if [ "$status" = D ]; then findings+=("$path: file deleted"); continue; fi
  if [ "$status" = A ]; then
    findings+=("$path: file added ($(git diff --numstat --no-renames "$base...HEAD" -- "$path" | cut -f1) lines)")
    continue
  fi
  if [ "$old_mode" != "$new_mode" ]; then findings+=("$path: file mode $old_mode -> $new_mode"); fi
  read -r added removed _ < <(git diff --numstat --no-renames "$base...HEAD" -- "$path")
  if [ "${added:-0}" != 0 ] || [ "${removed:-0}" != 0 ]; then findings+=("$path: +$added -$removed lines"); fi
done < <(git diff --raw --no-renames "$base...HEAD")

# added_lines PATH: the added lines of a file, without the leading "+".
added_lines() { git diff -U0 --no-ext-diff --no-renames "$base...HEAD" -- "$1" | sed -n '/^@@/,$p' | sed -n 's/^+//p'; }

# Suppressions: the same words in every file of code, so nobody has to know which tool reads them.
suppression='@SuppressWarnings|@NullUnmarked|@Disabled|@ts-(expect-error|ignore|nocheck)|[^[:alnum:]_]as any([^[:alnum:]_]|$)|eslint-disable|prettier-ignore|spotless:off|shellcheck disable|gitleaks:allow|cspell:(disable|ignore)|NOSONAR|NOPMD'
while IFS= read -r path; do
  [[ $path =~ \.(java|tsx?|jsx?|mjs|css|sh|sql|ya?ml|feature)$ ]] || continue
  [[ $path =~ $protected ]] && continue # a finding already
  while IFS= read -r line; do
    findings+=("$path: suppression added: $(sed -E 's/^[[:space:]]+//' <<< "$line" | cut -c1-120)")
  done < <(added_lines "$path" | grep -E -- "$suppression")
done < <(git -c core.quotePath=false diff --name-only --no-renames --diff-filter=d "$base...HEAD")

# Schema integrity: the schema of the running database is a promise too. A migration that is
# already on `main` has run in production and Flyway checks its checksum at the start, so it is
# never edited, deleted or renamed (a fix is a new migration). A line of the schema snapshot
# (src/test/resources/schema/schema.txt) that is removed or changed can break the version that is
# running. Both need `Schema-Change: <reason>` in a commit message. Added migrations and added lines
# are the normal way and pass, but not a risk that a migration accepts with `-- schema-diff: <reason>`
# (it can delete rows without a change of the snapshot).
schema_findings=()
migration='^src/main/resources/de/fourteen/(notes/)?[^/]+/migration/V[^/]+\.sql$'
snapshot='src/test/resources/schema/schema.txt'
while IFS=$'\t' read -r meta path; do
  [ -n "$path" ] || continue
  read -r _ _ _ _ status <<< "${meta#:}"
  if [[ $path =~ $migration ]] && [ "$status" != A ]; then
    schema_findings+=("$path: applied migration $([ "$status" = D ] && echo deleted || echo changed) (Flyway fails the start on a changed checksum; a fix is a new migration)")
  fi
  if [[ $path =~ $migration ]] && [ "$status" = A ] && added_lines "$path" | grep -E -- '--[[:space:]]*schema-diff:' > /dev/null; then
    schema_findings+=("$path: a risky statement is accepted (-- schema-diff:)")
  fi
  if [ "$path" = "$snapshot" ] && [ "$status" != A ]; then
    if [ "$status" = D ]; then schema_findings+=("$path: schema snapshot deleted"); continue; fi
    read -r _ removed _ < <(git diff --numstat --no-renames "$base...HEAD" -- "$path")
    if [ "${removed:-0}" != 0 ]; then schema_findings+=("$path: $removed lines removed or changed (a column, constraint or index is gone or different)"); fi
  fi
done < <(git diff --raw --no-renames "$base...HEAD")

# report TITLE KEYWORD FINDING...: the findings are shown; they pass when a commit of the branch
# has a line `KEYWORD: <reason>`. Returns 1 for an undeclared finding.
report() {
  local title=$1 keyword=$2 declared
  shift 2
  declared=$(git log "$base..HEAD" --format=%B | grep -E "^$keyword: *[^ ]" | sed -E "s/^$keyword: *//")
  {
    echo "### $title"
    echo
    printf -- '- %s\n' "$@"
    echo
  } | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" >&2
  if [ -z "$declared" ]; then
    echo "harness-integrity: undeclared. If the change is intended, say why in a commit message: $keyword: <reason>" >&2
    case "$keyword" in
      Schema-Change) echo "harness-integrity: declare only when the running version still starts and reads its data; a fix of an applied migration is a new migration. Never declare to get green." >&2 ;;
      *) echo "harness-integrity: declare only when the task needs the change and name the real reason; never to get green, and never to loosen a gate." >&2 ;;
    esac
    return 1
  fi
  {
    echo "Declared:"
    printf -- '- %s\n' "$declared"
  } | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" >&2
}

code=0
if [ "${#findings[@]}" -eq 0 ] && [ "${#schema_findings[@]}" -eq 0 ]; then
  echo "harness-integrity: no protected file of the harness changes and no suppression is added."
  exit 0
fi
if [ "${#findings[@]}" -gt 0 ]; then
  report "Harness integrity" Harness-Change "${findings[@]}" || code=1
fi
if [ "${#schema_findings[@]}" -gt 0 ]; then
  report "Schema integrity" Schema-Change "${schema_findings[@]}" || code=1
fi
exit "$code"

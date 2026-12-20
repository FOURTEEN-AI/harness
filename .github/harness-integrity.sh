#!/usr/bin/env bash
# Harness integrity: the checks of the harness themselves stay as strong as they are on `main`.
# A branch must not get green by loosening a gate (a lowered threshold, a removed CI step, a
# `continue-on-error`, a raised baseline, a switched-off lint rule, a shorter policy). The files
# that make up the gates are listed in $protected. Against `origin/main` (override with
# HARNESS_BASE) the script finds, in these files only:
#   - a deleted file, a renamed file, a changed file mode,
#   - a removed or changed line (the old half of a changed line counts as removed),
#   - an added line that switches a check off (see $loosening; comment lines do not count).
# Adding a check (only added lines) passes. Exceptions keep their place: the lists in $exceptions
# (accepted findings with a reason, ignored CVEs) may grow and shrink freely; every added entry is
# shown in the summary as a notice, never as a failure. Anything else needs a declaration: a line
# `Harness-Change: <reason>` in the message of a commit of the branch. A declaration is not an
# approval: it makes the change visible (job summary, commit history) for the review.
#
# The script and the list come from `main` in CI (ci.yml, job `harness-integrity`) and in the
# pre-push hook, so a branch cannot shorten the list or weaken the rules; a change to them applies
# once it is merged. Dependabot's pull requests are not checked (they bump versions in these files).
#
# Usage: harness-integrity.sh          check the current branch against the base
#        harness-integrity.sh --list   print the protected files of the working tree
# Exit 0: nothing found, or every finding is declared. 1: an undeclared finding. 2: no base.
set -uo pipefail

protected='^(\.github/(workflows/[^/]+|[^/]+\.(sh|tsv|yml))|\.githooks/[^/]+|\.claude/(settings\.json|hooks/[^/]+)|\.devcontainer/.+|policy/[^/]+|build\.gradle|settings\.gradle|pitest-all-baseline\.txt|_typos\.toml|\.gitleaks\.toml|\.lychee\.toml|\.markdownlint(-cli2)?\.jsonc|\.spectral\.yaml|\.trivyignore|\.fossa\.yml|\.habit-hooks/config\.toml|frontend/(\.habit-hooks/config\.toml|eslint\.config\.js|playwright\.config\.ts|vite\.config\.ts|tsconfig\.json|knip\.json|cspell\.json|\.prettierrc\.json))$'
# Files that are nothing but a list of exceptions to a check: an added line is a notice, a removed
# line (a stricter check) or a deleted file is not a finding.
exceptions='^(\.github/fossa-accepted\.tsv|\.trivyignore)$'
loosening='continue-on-error|\|\| *true|--no-verify|ignoreFailures|failOnError *[:=] *false|enabled *[:=] *false|if: *false|SKIP_[A-Z_]+|--continue|-x +[a-zA-Z:]+|--exclude-task|["'\'']off["'\'']|--no-fail|--exit-zero'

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
notices=()
# --raw: ":<old mode> <new mode> <old sha> <new sha> <status>\t<path>"; --no-renames: a rename is a
# deletion plus an addition, so it cannot hide a removal.
while IFS=$'\t' read -r meta path; do
  [ -n "$path" ] || continue
  [[ $path =~ $protected ]] || continue
  read -r old_mode new_mode _ _ status <<< "${meta#:}"
  if [[ $path =~ $exceptions ]]; then
    while IFS= read -r line; do
      [ -n "$line" ] && notices+=("$path: exception added: ${line:1}")
    done < <(git diff --no-renames -U0 "$base...HEAD" -- "$path" | sed -n '/^@@/,$p' | grep '^+')
    continue
  fi
  if [ "$status" = D ]; then findings+=("$path: file deleted"); continue; fi
  if [ "$status" = M ] && [ "$old_mode" != "$new_mode" ]; then findings+=("$path: file mode $old_mode -> $new_mode"); fi
  # Content lines only: everything after the first hunk header (the file header starts with ---/+++).
  diff_body=$(git diff --no-renames -U0 "$base...HEAD" -- "$path" | sed -n '/^@@/,$p')
  while IFS= read -r line; do
    [ -n "$line" ] && findings+=("$path: removed line: ${line:1}")
  done < <(grep '^-' <<< "$diff_body")
  while IFS= read -r line; do
    [ -n "$line" ] && findings+=("$path: switches a check off: ${line:1}")
  done < <(grep '^+' <<< "$diff_body" | grep -vE '^\+[[:space:]]*(#|//)' | grep -E "$loosening")
done < <(git diff --raw --no-renames "$base...HEAD")

if [ "${#notices[@]}" -gt 0 ]; then
  {
    echo "### Harness integrity: exceptions added (a notice, not a failure)"
    echo
    printf -- '- %s\n' "${notices[@]}"
    echo
  } | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" >&2
fi

if [ "${#findings[@]}" -eq 0 ]; then
  echo "harness-integrity: no protected file of the harness loses a line or switches a check off."
  exit 0
fi

declared=$(git log "$base..HEAD" --format=%B | grep -E '^Harness-Change: *[^ ]' | sed -E 's/^Harness-Change: *//')
{
  echo "### Harness integrity"
  echo
  echo "The branch changes the harness itself against $base:"
  echo
  printf -- '- %s\n' "${findings[@]}"
  echo
} | tee "${GITHUB_STEP_SUMMARY:-/dev/null}" >&2

if [ -z "$declared" ]; then
  echo "harness-integrity: undeclared. If the change is intended, say why in a commit message: Harness-Change: <reason>" >&2
  exit 1
fi
{
  echo "Declared:"
  printf -- '- %s\n' "$declared"
} | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" >&2
exit 0

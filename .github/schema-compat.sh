#!/usr/bin/env bash
# Compatibility of the running version with the new schema. The version on `main` is what runs in
# production, and what a rollback goes back to; the migrations of this branch run before the new
# version starts. This runs the integration tests of `main` (they call the real API against
# PostgreSQL, so every SQL statement of the code of `main`) on the schema that the migrations of this
# branch produce. A column that the running code still reads must not go in the same change as the
# code that stops reading it: first the code, then, in a later change, the column.
#
# Nothing to check when the branch does not change a migration, or when `main` has no migrations yet
# (the first change that introduces them). Against `origin/main`; override with SCHEMA_COMPAT_BASE.
# The tests: SCHEMA_COMPAT_TESTS (default `*ApiTest`). Exit 0: compatible or nothing to check.
# 1: a test of `main` fails on the schema of the branch. 2: no base.
set -euo pipefail
root="$(git rev-parse --show-toplevel)"
cd "$root"
base="${SCHEMA_COMPAT_BASE:-origin/main}"
git rev-parse --verify -q "$base^{commit}" > /dev/null || { echo "schema-compat: no base $base (git fetch origin main)" >&2; exit 2; }
migrations='src/main/resources/de/fourteen/*/migration/*'

# The working tree counts (a migration that is not committed yet), so does a new, untracked file.
if git diff --quiet "$base" -- "$migrations" && [ -z "$(git ls-files --others --exclude-standard -- "$migrations")" ]; then
  echo "schema-compat: the branch changes no migration, nothing to check."
  exit 0
fi
if ! git ls-tree -r --name-only "$base" | grep -E '^src/main/resources/de/fourteen/[^/]+/migration/V' > /dev/null; then
  echo "schema-compat: $base has no migrations yet, nothing to check."
  exit 0
fi

work="$(mktemp -d)"
trap 'git worktree remove --force "$work/base" 2> /dev/null || true; rm -rf "$work"' EXIT
git worktree add --detach -q "$work/base" "$base"

# The code of main with the migrations of the branch.
resources="src/main/resources/de/fourteen"
find "$work/base/$resources" -type d -name migration -prune -exec rm -rf {} +
for dir in "$root/$resources"/*/migration; do
  [ -d "$dir" ] || continue
  context="$(basename "$(dirname "$dir")")"
  mkdir -p "$work/base/$resources/$context"
  cp -R "$dir" "$work/base/$resources/$context/migration"
done

echo "schema-compat: the tests of $base on the migrations of the branch"
cd "$work/base"
./gradlew test --no-build-cache --tests "${SCHEMA_COMPAT_TESTS:-*ApiTest}"
echo "schema-compat: the version on $base works on the new schema."

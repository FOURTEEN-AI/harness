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
# 1: a test of `main` fails on the schema of the branch, or a new migration is not newer than every
# migration of the base. 2: no base.
set -euo pipefail
root="$(git rev-parse --show-toplevel)"
cd "$root"
base="${SCHEMA_COMPAT_BASE:-origin/main}"
git rev-parse --verify -q "$base^{commit}" > /dev/null || { echo "schema-compat: no base $base (git fetch origin main)" >&2; exit 2; }
migrations='src/main/resources/de/fourteen/notes/*/migration/*'

# The working tree counts (a migration that is not committed yet), so does a new, untracked file.
if git diff --quiet "$base" -- "$migrations" && [ -z "$(git ls-files --others --exclude-standard -- "$migrations")" ]; then
  echo "schema-compat: the branch changes no migration, nothing to check."
  exit 0
fi
if ! git ls-tree -r --name-only "$base" | grep -E '^src/main/resources/de/fourteen/notes/[^/]+/migration/V' > /dev/null; then
  echo "schema-compat: $base has no migrations yet, nothing to check."
  exit 0
fi

# Order: Flyway refuses to start when a migration has a lower version than one that already ran
# (out-of-order is off). Versions are dates, and a branch can be older than a migration that was
# merged meanwhile; such a migration needs a new version, higher than every one on the base.
version() { sed -E 's|.*/V([0-9]{8}_[0-9]{2})__[^/]*$|\1|'; }
newest=$(git ls-tree -r --name-only "$base" | grep -E '^src/main/resources/de/fourteen/notes/[^/]+/migration/V[^/]+\.sql$' | version | sort | tail -1)
older=()
while IFS= read -r file; do
  [ -n "$file" ] || continue
  v=$(version <<< "$file")
  [[ "$v" > "$newest" ]] || older+=("$file (V$v, the base has V$newest)")
done < <({ git diff --name-only --diff-filter=A "$base" -- "$migrations"; git ls-files --others --exclude-standard -- "$migrations"; } | grep -E '/V[^/]+\.sql$' || true)
if [ "${#older[@]}" -gt 0 ]; then
  echo "schema-compat: new migrations must have a higher version than every migration of $base;" \
    "Flyway would refuse to start. Rename them to a version after V$newest:" >&2
  printf '  %s\n' "${older[@]}" >&2
  exit 1
fi

work="$(mktemp -d)"
trap 'git worktree remove --force "$work/base" 2> /dev/null || true; rm -rf "$work"' EXIT
git worktree add --detach -q "$work/base" "$base"

# The code of main with the migrations of the branch.
resources="src/main/resources/de/fourteen/notes"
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

#!/usr/bin/env bash
# Tests of the shellcheck gate (shellcheck.sh): a script with a warning fails, a clean one passes,
# and a style note alone does not fail. Needs shellcheck.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
fail=0
check() { # description, condition result
  if [ "$2" = 0 ]; then echo "ok   $1"; else echo "FAIL $1"; fail=1; fi
}

printf '#!/usr/bin/env bash\necho "$1"\n' > "$dir/clean.sh"
.github/shellcheck.sh "$dir/clean.sh" > /dev/null 2>&1
check "a clean script passes" $?

printf '#!/usr/bin/env bash\ncd /nowhere\nls\n' > "$dir/warning.sh"
.github/shellcheck.sh "$dir/warning.sh" > /dev/null 2>&1
[ $? -ne 0 ]
check "a warning (cd without exit) fails" $?

printf '#!/usr/bin/env bash\ntrue && echo a || echo b\n' > "$dir/note.sh"
.github/shellcheck.sh "$dir/note.sh" > /dev/null 2>&1
check "a style note alone passes" $?

exit "$fail"

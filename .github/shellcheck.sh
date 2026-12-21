#!/usr/bin/env bash
# Lints every shell script of the repository (shellcheck): the files that git tracks or would track
# (so not node_modules or build) and that end in .sh, live in .githooks/, or start with a shell
# shebang. Findings of severity warning and above fail; style notes do not. Rules: .shellcheckrc. Needs shellcheck
# (.devcontainer/install-shellcheck.sh). Usage: shellcheck.sh [file...] (default: all scripts).
set -euo pipefail
cd "$(dirname "$0")/.."

if [ "$#" -gt 0 ]; then
  files=("$@")
else
  files=()
  while IFS= read -r f; do
    [ -f "$f" ] || continue
    case "$f" in
      *.sh | .githooks/*) files+=("$f") ;;
      *) first=""; read -r first < "$f" 2> /dev/null || true
         [[ $first =~ ^#!.*[[:space:]/](bash|dash|ksh|sh)([[:space:]]|$) ]] && files+=("$f") ;;
    esac
  done < <(git ls-files --cached --others --exclude-standard)
fi

[ "${#files[@]}" -gt 0 ] || { echo "shellcheck: no scripts found" >&2; exit 1; }
shellcheck --severity=warning --external-sources "${files[@]}"
echo "shellcheck: ${#files[@]} scripts ok"

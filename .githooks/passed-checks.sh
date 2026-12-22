# shellcheck shell=bash
# Sourced by the pre-commit hook and the stop hook of Claude Code (.claude/hooks/fast-checks-stop.sh).
# The two run the same checks. What either of them has passed, neither runs again on the same content:
# not the other hook, and not the same one in a second run (a commit that is tried again). The names of the passed checks are kept in the Git directory, together with the state
# they were passed on (a hash of the whole working tree, new files included, and of origin/main, which
# the smell check compares with). Any change of a file makes the record worthless.
# Not a proof for anybody else: CI never reads it.
#
#   passed_start            takes the state; call it before the checks read the files
#   passed ENTRIES          true when every line of ENTRIES was passed on this state
#   passed_end ENTRIES      records the lines, unless a file changed since passed_start

passed_state() {
  local index state=""
  index="$(mktemp)"
  # -p: with a newer time than the real index, Git would miss a file changed just now with the same size.
  if cp -p "$(git rev-parse --git-path index)" "$index" 2> /dev/null \
    && GIT_INDEX_FILE="$index" git add -A 2> /dev/null; then
    state="$(GIT_INDEX_FILE="$index" git write-tree 2> /dev/null)"
  fi
  rm -f "$index"
  # Without a state nothing counts as passed.
  [ -n "$state" ] && echo "$state $(git rev-parse -q --verify "${SMELLS_BASE:-origin/main}")"
}

passed_start() {
  passed_file="$(git rev-parse --git-path passed-checks)"
  passed_before="$(passed_state)"
  passed_list=""
  if [ -n "$passed_before" ] && [ "$(head -1 "$passed_file" 2> /dev/null)" = "$passed_before" ]; then
    passed_list="$(tail -n +2 "$passed_file")"
  fi
}

passed() {
  local entry
  [ -n "$passed_list" ] || return 1
  while IFS= read -r entry; do
    grep -qxF -- "$entry" <<< "$passed_list" || return 1
  done <<< "$1"
}

passed_end() {
  [ -n "$1" ] && [ -n "$passed_before" ] && [ "$(passed_state)" = "$passed_before" ] || return 0
  printf '%s\n' "$passed_before" "$passed_list" "$1" | sed '/^$/d' > "$passed_file.$$" \
    && mv "$passed_file.$$" "$passed_file"
}

# passed_log LOG: false when the check skipped itself (a missing tool): that is no pass.
passed_log() { ! grep -qE 'is not installed|skipping|skipped; CI' "$1"; }

# passed_entries NAME FILE...: the entries of a check that reads only the files it is given.
passed_entries() {
  local name=$1
  shift
  printf "$name %s\n" "$@"
}

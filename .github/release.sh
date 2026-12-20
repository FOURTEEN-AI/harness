#!/usr/bin/env bash
# Semantic Versioning from Conventional Commits. The version is the latest tag `vMAJOR.MINOR.PATCH`;
# the commits since that tag decide the next one (merge commits are ignored):
#   `<type>!:` or `BREAKING CHANGE:` in the body   major
#   `feat`                                         minor
#   `fix`, `perf`                                  patch
#   anything else (docs, test, build, ci, ...)     no release
# Without a tag the first release is 0.1.0.
#
# Usage: release.sh next [rev]      print the next version (without `v`), nothing when no commit calls for one
#        release.sh lint <range>    check that every subject in the range is a Conventional Commit
set -uo pipefail
cd "$(git rev-parse --show-toplevel)" || exit 2

types='feat|fix|perf|docs|test|build|ci|chore|refactor|style|revert'
subject_re="^($types)(\\([a-z0-9._/ -]+\\))?(!)?: [^ ].*"

case "${1:-}" in
  next)
    rev="${2:-HEAD}"
    tag=$(git describe --tags --match 'v[0-9]*.[0-9]*.[0-9]*' --abbrev=0 "$rev" 2> /dev/null) || tag=""
    if [ -z "$tag" ]; then echo "0.1.0"; exit 0; fi
    level=0 # 1 patch, 2 minor, 3 major
    while IFS= read -r -d '' message; do
      subject=${message%%$'\n'*}
      if [[ $subject =~ $subject_re ]]; then
        type=${BASH_REMATCH[1]}
        if [ -n "${BASH_REMATCH[3]}" ] || grep -qE '^BREAKING[ -]CHANGE: ' <<< "$message"; then bump=3
        elif [ "$type" = feat ]; then bump=2
        elif [ "$type" = fix ] || [ "$type" = perf ]; then bump=1
        else bump=0; fi
        [ "$bump" -gt "$level" ] && level=$bump
      fi
    done < <(git log --no-merges -z --format=%B "$tag..$rev")
    [ "$level" -eq 0 ] && exit 0
    IFS=. read -r major minor patch <<< "${tag#v}"
    case $level in
      3) echo "$((major + 1)).0.0" ;;
      2) echo "$major.$((minor + 1)).0" ;;
      1) echo "$major.$minor.$((patch + 1))" ;;
    esac
    ;;
  lint)
    status=0
    while IFS=$'\t' read -r sha subject; do
      [ -n "$sha" ] || continue
      if ! [[ $subject =~ $subject_re ]]; then
        echo "release: ${sha:0:9} is not a Conventional Commit: $subject" >&2
        status=1
      fi
    done < <(git log --no-merges --format=$'%H\t%s' "${2:?range}")
    [ "$status" -eq 0 ] || echo "release: expected <type>[(scope)][!]: <description>, type one of: ${types//|/, }" >&2
    exit "$status"
    ;;
  *)
    echo "usage: release.sh next [rev] | lint <range>" >&2
    exit 2
    ;;
esac

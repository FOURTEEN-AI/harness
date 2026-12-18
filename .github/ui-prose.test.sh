#!/usr/bin/env bash
# Tests of the UI prose lint (ui-prose.sh and the rules of .vale/styles/HarnessUi): the texts are
# found in the components, and every rule fires on a text that breaks it. Needs vale.
set -uo pipefail
cd "$(dirname "$0")/.."
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
fail=0
check() { # description, condition result
  if [ "$2" = 0 ]; then echo "ok   $1"; else echo "FAIL $1"; fail=1; fi
}

.github/ui-prose.sh --extract | grep -qx 'Speichern'
check "extract finds the text of a button" $?
.github/ui-prose.sh --extract | grep -qx 'Zeitpunkt der Erinnerung'
check "extract finds an aria-label" $?
! .github/ui-prose.sh --extract | grep -qE '^(POST|Content-Type)$'
check "extract leaves out HTTP words" $?

lint() { printf '%s\n' "$1" > "$dir/ui.txt"; vale --config .vale-ui.ini --no-wrap "$dir/ui.txt" > /dev/null; }
lint 'Notiz speichern'
check "a clean text passes" $?
! lint 'Reminder setzen'
check "an English term fails" $?
! lint 'Eintrag gelöscht'
check "a second word for a note fails" $?
! lint 'Gespeichert!'
check "an exclamation mark fails" $?
! lint 'Lädt...'
check "three dots fail" $?
! lint 'Notiz  gespeichert'
check "a double space fails" $?
exit "$fail"

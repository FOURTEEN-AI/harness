#!/usr/bin/env bash
# Test of the rules file of .github/dast.sh: a rule in the file lets its finding pass, and only that
# finding. The scan runs once with a rules file that ignores a single rule; it must still fail
# because of the other findings, and its report must show the ignored rule as IGNORE, not as FAIL.
# In the same run the DOM XSS scan attacks a site whose second page is vulnerable on purpose and must find the hole.
# Needs Docker, the jar and the API description (see dast.sh); takes as long as the scan.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
ignored=10049 # Non-Storable Content: the scan reports it on every run
other=10105   # Authentication Credentials Captured: the scan reports it on every run

failed=0
check() { # name, ok|fail
  if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi
}

printf '%s\tIGNORE\tonly this rule\n' "$ignored" > "$T/rules.tsv"
RULES="$T/rules.tsv" DOM_PAGE="$root/.github/dast/dom-xss-vulnerable.html" "$root/.github/dast.sh" > "$T/out" 2>&1
code=$?

name="a finding of a rule that is not in the file fails the scan"
[ "$code" -ne 0 ] && grep -q "FAIL-NEW: [1-9]\|WARN-NEW: [1-9]" "$T/out" && check "$name" ok || check "$name" fail

name="the finding of that rule is named in the report"
grep -q "^\(FAIL\|WARN\)-NEW: .*\[$other\]" "$T/out" && check "$name" ok || check "$name" fail

name="a rule in the file is ignored, not failed"
grep -q "^IGNORE: .*\[$ignored\]" "$T/out" && ! grep -q "^\(FAIL\|WARN\)-NEW: .*\[$ignored\]" "$T/out" && check "$name" ok || check "$name" fail

name="the DOM XSS scan finds the hole of a vulnerable page that is not the first"
grep -q "/second.html" <<< "$(grep -A3 "^FAIL-NEW: .*\[40026\]" "$T/out")" && check "$name" ok || check "$name" fail

[ "$failed" -eq 0 ] || cat "$T/out"
exit $failed

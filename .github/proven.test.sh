#!/usr/bin/env bash
# Test of .github/proven.sh against a fake `gh`: only a merged pull request with the same tree, a green CI
# and its results spares main the checks; everything else runs them.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
failed=0

mkdir "$T/bin"
# Answers from the files in $T/api, one per kind of request, through the real jq filter of the script.
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
case $2 in
  */git/commits/main1) f=tree-main ;;
  */git/commits/*) f=tree-head ;;
  */pulls) f=pulls ;;
  */workflows/ci.yml/runs*event=pull_request*status=success*head_sha=head1) f=runs ;;
  */runs/77/artifacts*) f=artifacts ;;
  *) echo "unexpected: $*" >&2; exit 1 ;;
esac
[ -f "$API/$f" ] || exit 1
jq -r "$4" "$API/$f"
GH
chmod +x "$T/bin/gh"

reset() {
  rm -rf "$T/api"; mkdir "$T/api"
  echo '{"tree":{"sha":"t1"}}' | tee "$T/api/tree-main" > "$T/api/tree-head"
  echo '[{"number":5,"merged_at":"2026-01-01","base":{"ref":"main"},"head":{"sha":"head1"}}]' > "$T/api/pulls"
  echo '{"workflow_runs":[{"id":77}]}' > "$T/api/runs"
  echo '{"artifacts":[{"name":"jgiven-results","expired":false},{"name":"cucumber-jgiven","expired":false},{"name":"x","expired":true}]}' > "$T/api/artifacts"
}
expect() {  # expect <name> <run>
  : > "$T/output"
  API="$T/api" PATH="$T/bin:$PATH" GH_REPO=o/r SHA=main1 GITHUB_OUTPUT="$T/output" GITHUB_STEP_SUMMARY=/dev/null \
    "$root/.github/proven.sh" > "$T/log" 2>&1
  code=$?
  if [ "$code" = 0 ] && [ "$(cat "$T/output")" = "run=$2" ]; then echo "ok   $1"; else echo "FAIL $1"; cat "$T/log" "$T/output"; failed=1; fi
}

reset; expect "same tree, green CI" 77
reset; echo '{"tree":{"sha":"t2"}}' > "$T/api/tree-head"; expect "main had moved" ""
reset; echo '[]' > "$T/api/pulls"; expect "a direct push" ""
reset; sed -i 's/"2026-01-01"/null/' "$T/api/pulls"; expect "a pull request that is not merged" ""
reset; sed -i 's/"main"/"other"/' "$T/api/pulls"; expect "a pull request to another branch" ""
reset; echo '{"workflow_runs":[]}' > "$T/api/runs"; expect "no green CI" ""
reset; sed -i 's/"expired":false/"expired":true/' "$T/api/artifacts"; expect "the results are expired" ""
for f in tree-main tree-head pulls runs artifacts; do reset; rm "$T/api/$f"; expect "an error of the API ($f)" ""; done
exit "$failed"

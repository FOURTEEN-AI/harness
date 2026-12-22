#!/usr/bin/env bash
# Test of .github/adr-review.sh in a throwaway repository with a fake claude: which ADRs apply, what the
# call may do, and what happens to its answer. No network, no tokens. How well the real one judges is
# measured by .github/adr-review/eval.sh.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
equal() { if [ "$2" = "$3" ]; then check "$1" ok; else check "$1" no; printf '  want: %s\n  got:  %s\n' "$2" "$3"; fi; }

# The script reads the ADRs from where it lies: a copy with ADRs of the test.
mkdir -p "$T/h/.github/adr-review" "$T/h/docs/adr" "$T/bin" "$T/r/src"
cp "$root/.github/adr-review.sh" "$T/h/.github/"; cp "$root/.github/adr-review/prompt.md" "$T/h/.github/adr-review/"
adr() { printf -- '---\n%s\n---\n\n# %s\n\n- **Status:** %s\n' "$2" "$1" "$3" > "$T/h/docs/adr/$1-x.md"; }
adr 0001 "paths: '^src/.+\.(java|ts)\$'
except: '\.test\.ts\$'" Accepted
adr 0002 "commits: '^Harness-Change:'" Proposed
adr 0003 "paths: '.'" 'Superseded by [0001](0001-x.md)'

# The fake logs its arguments, its directory and the prompt, and answers from a file per call.
cat > "$T/bin/claude" <<'C'
#!/usr/bin/env bash
cat > "$T/prompt.$$"; echo "$*" >> "$T/args"; ls -a > "$T/tree"; echo x >> "$T/calls"
[ -e "$T/fail" ] && { rm "$T/fail"; exit 1; }
cat "$T/answer"
C
chmod +x "$T/bin/claude"
export T PATH="$T/bin:$PATH" ADR_REPO="$T/r"
answer() { jq -nc --argjson f "$1" '{is_error: false, total_cost_usd: 0.1, structured_output: {findings: $f}}' > "$T/answer"; }
review() { rm -f "$T"/prompt.* "$T/args" "$T/calls"; "$T/h/.github/adr-review.sh" review main HEAD > "$T/out" 2> "$T/err"; }
selected() { "$T/h/.github/adr-review.sh" select main HEAD | cut -f1 | tr '\n' ' '; }

cd "$T/r" || exit 1
git init -q -b main; echo a > README.md; ln -s /etc/passwd link; git add -A; git commit -q -m base
branch() { git checkout -q main; git checkout -q -b "$1"; mkdir -p src; }
commit() { git add -A; git commit -q -m "$1"; }

branch java; echo 'int a = 1;' > src/Prüfung.java; commit "feat: a"
equal "a path selects its ADR" "0001 " "$(selected)"
branch excepted; echo 'x' > src/a.test.ts; commit "test: a"
equal "an excepted path selects nothing" "" "$(selected)"
answer '[]'; review
equal "without an ADR there is no call" '{"adrs":[]} 0' "$(cat "$T/out") $(cat "$T/calls" 2> /dev/null | wc -l)"
branch declared; echo b >> README.md; commit "docs: b

Harness-Change: b"
equal "a commit message selects its ADR; a superseded one never applies" "0002 " "$(selected)"

git checkout -q java
answer '[{"adr":"0001","file":"src/Prüfung.java","quote":"  int a = 1;","violation":"v","fix":"f"},
  {"adr":"0001","file":"src/Prüfung.java","quote":"int b = 2;","violation":"invented","fix":"f"},
  {"adr":"0001","file":"src/Other.java","quote":"int a = 1;","violation":"wrong file","fix":"f"}]'
review; code=$?
equal "a finding is reported; one with an invented quote or file is dropped" "0 findings 1 2" \
  "$code $(jq -r '.adrs[0] | "\(.status) \(.findings | length) \(.dropped)"' "$T/out")"
if grep -q -- '--restricted --safe-mode .*--tools Read,Grep,Glob .*--permission-mode dontAsk' "$T/args"; then check "the call can only read" ok; else check "the call can only read" no; fi
if grep -qxE '\.git|link' "$T/tree"; then check "it gets the files without Git and without symbolic links" no; else check "it gets the files without Git and without symbolic links" ok; fi
if grep -q '^+int a = 1;' "$T"/prompt.* && grep -q '^feat: a' "$T"/prompt.* && grep -q '^# 0001' "$T"/prompt.*; then check "the prompt has the ADR, the diff and the message" ok; else check "the prompt has the ADR, the diff and the message" no; fi

answer '[]'; touch "$T/fail"; review; code=$?
equal "a failed call is repeated once" "0 ok 2" "$code $(jq -r '.adrs[0].status' "$T/out") $(wc -l < "$T/calls")"
echo '{"is_error":true,"result":"limit reached"}' > "$T/answer"; review; code=$?
equal "a call that keeps failing is 'not checked', never 'ok'" "1 not checked" "$code $(jq -r '.adrs[0].status' "$T/out")"
if grep -q 'limit reached' "$T/err"; then check "the reason is named" ok; else check "the reason is named" no; fi

branch two; echo 'int a;' > src/A.java; commit "feat: a

Harness-Change: a"
answer '[]'; review
equal "each ADR gets its own call" "0001 0002 2" "$(jq -r '[.adrs[].adr] | join(" ")' "$T/out") $(wc -l < "$T/calls")"
ADR_BUNDLED=1 review
equal "bundled is one call for all" "0001 0002 1" "$(jq -r '[.adrs[].adr] | join(" ")' "$T/out") $(wc -l < "$T/calls")"

# The ADRs of this repository have a head that can be read, and it selects what it should.
for f in "$root"/docs/adr/[0-9]*.md; do
  if [ "$(head -1 "$f")" = --- ] && grep -qE "^(paths|commits): '.+'\$" "$f"; then check "head of ${f##*/}" ok; else check "head of ${f##*/}" no; fi
done
exit "$failed"

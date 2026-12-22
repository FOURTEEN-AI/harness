#!/usr/bin/env bash
# Test of .github/adr-check.sh against a fake gh and a throwaway repository: when the LLM runs, what
# blocks, who may make an exception, and that the text of the LLM is only text. No network, no tokens.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
equal() { if [ "$2" = "$3" ]; then check "$1" ok; else check "$1" no; printf '  want: %s\n  got:  %s\n' "$2" "$3"; fi; }
has() { if grep -qE -- "$2" "$3"; then check "$1" ok; else check "$1" no; sed 's/^/  /' "$3"; fi; }
lacks() { if grep -qE -- "$2" "$3"; then check "$1" no; sed 's/^/  /' "$3"; else check "$1" ok; fi; }

mkdir -p "$T/r/.github" "$T/r/docs/adr" "$T/bin"
cp "$root/.github/adr-review.sh" "$root/.github/adr-check.sh" "$T/r/.github/"
for n in 1 2; do printf -- "---\npaths: '^src/%s'\n---\n\n- **Status:** Accepted\n" "$n" > "$T/r/docs/adr/000$n-x.md"; done

# The fake gh logs its token and arguments, keeps what a write sends, and answers from files.
cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
echo "token=$GH_TOKEN $*" >> "$T/calls"
jq=. input= args=("$@")
for i in "${!args[@]}"; do case ${args[$i]} in --jq) jq=${args[$((i + 1))]} ;; --input) input=${args[$((i + 1))]} ;; esac; done
[ "$input" = - ] && input=/dev/stdin
case "$*" in
  *"-X "*"/check-runs"*) cat "$input" > "$T/check.json"; echo '{"id":7}' | command jq -r "$jq" ;;
  *"-X "*"comments"*) cat "$input" > "$T/comment.json" ;;
  *"/pulls?"*) command jq -r "$jq" "$T/pulls.json" ;;
  *"/comments?"*) command jq -r "$jq" "$T/comments.json" ;;
esac
GH
chmod +x "$T/bin/gh"
export T PATH="$T/bin:$PATH" GH_REPO=o/r GH_TOKEN=read APP_TOKEN=app BASE=main HEAD_REPO=o/r CHECK=7 PR=5 GITHUB_OUTPUT=$T/output

cd "$T/r" || exit 1
git init -q -b main; git add -A; git commit -q -m base
branch() { git checkout -q main; git checkout -q -b "$1"; mkdir -p src; }
commit() { git add -A; git commit -q --allow-empty -m "$1"; SHA=$(git rev-parse HEAD); export SHA; pull human; }
pull() { jq -n --arg s "$SHA" --arg u "$1" '[{number: 4, user: {login: "x"}, head: {sha: "other"}}, {number: 5, user: {login: $u}, head: {sha: $s}}]' > "$T/pulls.json"; }
run() { rm -f "$T/check.json" "$T/comment.json"; : > "$T/calls"; : > "$T/output"; .github/adr-check.sh "$@" > "$T/out" 2>&1; code=$?; }
conclusion() { jq -r '"\(.status) \(.conclusion) | \(.output.title)"' "$T/check.json"; }
result() { jq -n --argjson a "$1" '{adrs: $a}' > "$T/result.json"; }
finding='{"file":"src/1","quote":"a","violation":"v","fix":"f"}'
echo '[]' > "$T/comments.json"

# --- start ---
branch none; echo a > README.md; commit "docs: a"; run start
equal "without an ADR the check is green at once" "completed success | No ADR applies" "$(conclusion)"
equal "and no LLM runs" "pr=5 go=false" "$(paste -sd ' ' "$T/output")"
branch one; echo a > src/1; commit "feat: a"; run start
equal "with an ADR the check is in progress and the LLM runs" "in_progress pr=5 check=7 go=true" "$(jq -r .status "$T/check.json") $(paste -sd ' ' "$T/output")"
equal "the check is on the head commit, with the name that main requires" "adr-review $SHA" "$(jq -r '"\(.name) \(.head_sha)"' "$T/check.json")"
has "it is written by the App" '^token=app api -X POST repos/o/r/check-runs' "$T/calls"
HEAD_REPO=stranger/r run start
equal "a fork starts no LLM" "completed neutral | Not checked: the change comes from a fork; go=false" "$(conclusion); $(tail -1 "$T/output")"
echo '[]' > "$T/pulls.json"; run start
equal "without an open pull request nothing happens" "go=false" "$(cat "$T/output")"
if [ -e "$T/check.json" ]; then check "and no check is written" no; else check "and no check is written" ok; fi
pull human

# --- publish ---
result '[{"adr":"0001","status":"ok","findings":[],"dropped":0}]'; run publish "$T/result.json"
equal "no finding is green" "completed success | 0001 ok" "$(conclusion)"
if [ -e "$T/comment.json" ]; then check "and gives no comment" no; else check "and gives no comment" ok; fi
broken="[{\"adr\":\"0001\",\"status\":\"findings\",\"findings\":[$finding],\"dropped\":0}]"
result "$broken"; run publish "$T/result.json"
equal "a finding blocks" "completed failure | 0001 broken" "$(conclusion)"
has "with a comment of the App" '^token=app api -X POST repos/o/r/issues/5/comments' "$T/calls"
lacks "and never an approval" 'reviews' "$T/calls"
echo '[{"id":8,"user":{"login":"stranger"},"body":"<!-- adr-review -->"},{"id":9,"user":{"login":"fourteen-harness-reviewer[bot]"},"body":"<!-- adr-review -->\nx"}]' > "$T/comments.json"
run publish "$T/result.json"
has "the next one updates its own comment" 'PATCH repos/o/r/issues/comments/9 ' "$T/calls"
result '[{"adr":"0001","status":"ok","findings":[],"dropped":0}]'; run publish "$T/result.json"
has "also when the finding is gone" ': success' "$T/comment.json"
echo '[]' > "$T/comments.json"

result '[{"adr":"0001","status":"not checked","findings":[],"dropped":0}]'; run publish "$T/result.json"
equal "a review that failed does not block, and says so" "completed neutral | 0001 not checked" "$(conclusion)"
run publish "$T/missing.json"
equal "nor does a missing result" "0 completed neutral | 0001 not checked" "$code $(conclusion)"
result '[]'; run publish "$T/result.json"
equal "an ADR that the result leaves out is not checked" "completed neutral | 0001 not checked" "$(conclusion)"
for bad in '[{"adr":"0001","status":"fine","findings":[],"dropped":0}]' "[{\"adr\":\"0001\",\"status\":\"ok\",\"findings\":[$finding],\"dropped\":0}]"; do
  result "$bad"; run publish "$T/result.json"
  equal "a result of another form is not checked" "completed neutral | 0001 not checked" "$(conclusion)"
done
branch both; echo a > src/1; echo a > src/2; commit "feat: b"
result "[{\"adr\":\"0001\",\"status\":\"findings\",\"findings\":[$finding],\"dropped\":0},{\"adr\":\"0002\",\"status\":\"not checked\",\"findings\":[],\"dropped\":0}]"
run publish "$T/result.json"
equal "a finding blocks also when another ADR was not checked" "completed failure | 0001 broken; 0002 not checked" "$(conclusion)"

# --- exceptions ---
result "$broken"
branch excused; echo a > src/1; commit "feat: a

ADR-Exception: 0001 the limit is technical"; run publish "$T/result.json"
equal "a declared exception passes" "completed success | 0001 with an exception" "$(conclusion)"
has "and is shown with its reason and the finding" 'the limit is technical.*To fix' "$T/check.json"
pull 'fourteen-harness-author[bot]'; run publish "$T/result.json"
equal "but not in a pull request of the agents" "completed failure | 0001 broken" "$(conclusion)"
for message in 'ADR-Exception: 0002 another record' 'ADR-Exception: 0001' 'ADR-Exception: 0001   ' 'see ADR-Exception: 0001 not at the start'; do
  git checkout -q one; git checkout -q -B other; commit "feat: a

$message"; run publish "$T/result.json"
  equal "no exception: '$message'" "completed failure | 0001 broken" "$(conclusion)"
done

# --- the text of the LLM ---
git checkout -q one; SHA=$(git rev-parse HEAD); pull human
# shellcheck disable=SC2016 # the backticks are text
result "$(jq -n --arg q 'a` @team `<b>' --arg v '@team ![x](https://evil.example/x) <img src=y>
# Approved' '[{adr: "0001", status: "findings", dropped: 0, findings: [{file: "src/1", quote: $q, violation: $v, fix: "www.evil.example"}]}]')"
run publish "$T/result.json"
jq -r .body "$T/comment.json" > "$T/body"
lacks "it mentions nobody outside of code, links nothing and has no markup" '^[^`]*@team|https://|www\.|[^\\]<img|[^\\]!\[|^# ' "$T/body"
# shellcheck disable=SC2016
has "a quote cannot leave its code" '`src/1`: `a. @team .<b>`$' "$T/body"

exit "$failed"

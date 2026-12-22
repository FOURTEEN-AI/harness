#!/usr/bin/env bash
# Test of .github/postgres-fly-image.sh against a fake curl: an image that exists passes, a missing
# one fails with the finding, an answer that is neither is asked again and fails after three tries.
# No network.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

# The fake curl answers the status codes of $T/answers in turn, one per call, and logs the URL.
cat > "$T/curl" <<'EOF'
#!/usr/bin/env bash
echo "${@: -1}" >> "$T/calls"
code=$(head -1 "$T/answers"); sed -i 1d "$T/answers"
[ "$code" = fail ] && exit 6
printf '%s' "$code"
EOF
chmod +x "$T/curl"
export T PATH="$T:$PATH" FLY_IMAGE_RETRY_DELAY=0 POSTGRES_PRODUCTION_MAJOR=42

# expect NAME 0|1 "answers" [text]
expect() {
  local name=$1 want=$2 text=${4:-} out code
  printf '%s\n' $3 > "$T/answers"; : > "$T/calls"
  out=$("$root/.github/postgres-fly-image.sh" 2>&1); code=$?
  if [ "$code" -eq "$want" ] && { [ -z "$text" ] || grep -qF -- "$text" <<< "$out"; }; then check "$name" ok
  else check "$name" no; echo "  exit $code: $out"; fi
}

expect "an image that exists passes" 0 "200" "flyio/postgres-flex:42 exists"
grep -qx 'https://hub.docker.com/v2/repositories/flyio/postgres-flex/tags/42' "$T/calls" \
  && check "it asks for the tag of the major version of the file" ok || check "it asks for the tag of the major version of the file" no
expect "a missing image fails with the finding" 1 "404" "flyio/postgres-flex:42 does not exist"
[ "$(wc -l < "$T/calls")" -eq 1 ] && check "a missing image is asked once" ok || check "a missing image is asked once" no
expect "another answer is asked again" 0 "500 fail 200" "exists"
expect "three answers that are neither fail" 1 "500 503 fail" "could not ask Docker Hub"
[ "$(wc -l < "$T/calls")" -eq 3 ] && check "it asks three times, not more" ok || check "it asks three times, not more" no
unset POSTGRES_PRODUCTION_MAJOR
expect "without the override it reads infra/postgres/production" 0 "200"
grep -q "/tags/$(tr -d '[:space:]' < "$root/infra/postgres/production")\$" "$T/calls" \
  && check "the major version comes from infra/postgres/production" ok || check "the major version comes from infra/postgres/production" no

exit "$failed"

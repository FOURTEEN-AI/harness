#!/usr/bin/env bash
# How well does .github/adr-review.sh judge? Runs it on the cases of cases/<adr>/<name>, each a change
# on top of the commit in cases/base: `violation-*` must give a finding for its ADR, `allowed-*` none.
# Calls Claude (costs tokens), so it runs by hand: after a change of an ADR, the prompt or the model.
#
#   eval.sh [pattern]    the cases whose path contains the pattern (default all)
# EVAL_RUNS   how often each case runs (default 1); the answers of a model vary
# EVAL_JOBS   how many cases at once (default 3); each starts one Claude per ADR that applies
# ADR_MODEL, ADR_BUNDLED: as in adr-review.sh. EVAL_OUT keeps the results (default a new directory).
# Findings for another ADR than the one of the case are listed for a human, not counted.
# Exit 0: every case as expected.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)

if [ "${1:-}" = --one ]; then  # --one <case> <run>
  case_dir=$here/cases/$2 out=$EVAL_OUT/${2//\//_}.$3
  repo=$(mktemp -d)
  trap 'rm -rf "$repo"' EXIT
  base=$(cat "$here/cases/base")
  git clone -q --shared --no-checkout "$root" "$repo/r"
  cd "$repo/r"
  git checkout -q --detach "$base"
  git apply --index "$case_dir/change.patch"
  git -c user.name=t -c user.email=t@t -c core.hooksPath=/dev/null commit -q -F "$case_dir/message.txt"
  "$root/.github/adr-review.sh" review "$base" HEAD > "$out.json" 2> "$out.err" || true
  exit 0
fi

export EVAL_OUT=${EVAL_OUT:-$(mktemp -d)}
mkdir -p "$EVAL_OUT"
cd "$here/cases"
start=$SECONDS
for dir in */*/; do
  dir=${dir%/}
  [[ $dir == *"${1:-}"* ]] || continue
  for ((run = 1; run <= ${EVAL_RUNS:-1}; run++)); do echo "$dir $run"; done
done > "$EVAL_OUT/list"
xargs -P "${EVAL_JOBS:-3}" -L 1 "$here/eval.sh" --one < "$EVAL_OUT/list"

declare -A hit miss clean false_alarm unchecked
wrong=0
while read -r dir run; do
  adr=${dir%%/*} name=${dir#*/} result=$EVAL_OUT/${dir//\//_}.$run.json
  status=$(jq -r --arg a "$adr" '[.adrs[] | select(.adr == $a) | .status][0] // "not selected"' "$result" 2> /dev/null || true)
  case $name:$status in
    violation-*:findings) hit[$adr]=$((${hit[$adr]:-0} + 1)) verdict=ok ;;
    violation-*:ok) miss[$adr]=$((${miss[$adr]:-0} + 1)) verdict=MISSED ;;
    allowed-*:ok | allowed-*:"not selected") clean[$adr]=$((${clean[$adr]:-0} + 1)) verdict=ok ;;
    allowed-*:findings) false_alarm[$adr]=$((${false_alarm[$adr]:-0} + 1)) verdict="FALSE ALARM" ;;
    *) unchecked[$adr]=$((${unchecked[$adr]:-0} + 1)) verdict="NOT CHECKED (${status:-no result})" ;;
  esac
  [ "$verdict" = ok ] || wrong=1
  echo "$verdict  $dir"
  jq -r --arg a "$adr" --arg v "$verdict" '.adrs[] | .adr as $n | .findings[] | select($n != $a or $v != "ok") | "    \($n) \(.file): \(.violation)"' "$result" 2> /dev/null || true
  jq -r '.adrs[] | select(.dropped > 0) | "    \(.adr): \(.dropped) finding(s) dropped, the quote is not in the change"' "$result" 2> /dev/null || true
done < "$EVAL_OUT/list"
echo
printf 'ADR   found  missed  clean  false alarm  not checked\n'
while read -r adr; do
  printf '%s  %5s  %6s  %5s  %11s  %11s\n' "$adr" "${hit[$adr]:-0}" "${miss[$adr]:-0}" "${clean[$adr]:-0}" "${false_alarm[$adr]:-0}" "${unchecked[$adr]:-0}"
done < <(cut -d/ -f1 "$EVAL_OUT/list" | sort -u)
cat "$EVAL_OUT"/*.json | jq -rs '[.[].adrs[].usd] | "\(length) judgements, \(add * 100 | round / 100) USD (list price)"'
echo "$((SECONDS - start)) s, results in $EVAL_OUT"
exit "$wrong"

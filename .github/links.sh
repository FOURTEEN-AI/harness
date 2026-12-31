#!/usr/bin/env bash
# Checks the links of the Markdown files. Needs lychee
# (.devcontainer/install-lychee.sh).
#   links.sh offline [file...]  relative links and #anchors, no network (a step of `build`)
#   links.sh online [file...]   also every URL, and the live app (the nightly workflow)
# Without files: every Markdown file of the repository. Online, the live app (LIVE_URL) is checked
# too, logged in with LIVE_LOGIN_NAME and LIVE_LOGIN_PASSWORD (basic auth, which lychee sends only
# to the host of LIVE_URL; empty LIVE_URL skips it). Fly stops the app when it is idle, so the check
# first waits until the app answers, at most LIVE_WAIT seconds (default 180). The findings are
# written to $REPORT (default build/links-report.md). Exit status 0: all links work, 2: broken
# links, anything else: the check itself failed.
set -euo pipefail
cd "$(dirname "$0")/.."

mode="${1:?usage: links.sh offline|online [file...]}"
shift || true
files=("$@")
[ ${#files[@]} -gt 0 ] || mapfile -t files < <(git ls-files '*.md')
report="${REPORT:-build/links-report.md}"
mkdir -p "$(dirname "$report")"
live="${LIVE_URL-https://harness.fourteen-it.de}"

# The first request starts a stopped app and can take longer than the timeout of lychee, which does
# not retry a page it reads links from. Any answer of the app will do, also 401; a 5xx is Fly's proxy
# or an app that is not ready.
wait_for_live() {
  local code deadline=$((SECONDS + ${LIVE_WAIT:-180}))
  until code=$(curl -s -o /dev/null --max-time 30 -w '%{http_code}' "$live/") && [ "$code" -lt 500 ]; do
    if [ "$SECONDS" -ge "$deadline" ]; then
      echo "links: $live does not answer (last HTTP status: $code)" >&2
      return 1
    fi
    sleep 2
  done
}

args=(--config .lychee.toml --format markdown --output "$report")
inputs=("${files[@]}")
case "$mode" in
  offline) args+=(--offline) ;;
  online)
    if [ -n "$live" ]; then
      wait_for_live
      auth="$(mktemp)"
      trap 'rm -f "$auth"' EXIT
      inputs+=("$live/")
      printf 'basic_auth = ["%s %s:%s"]\n' "$live" "${LIVE_LOGIN_NAME:?}" "${LIVE_LOGIN_PASSWORD:?}" > "$auth"
      args+=(--config "$auth")
    fi
    ;;
  *) echo "unknown mode $mode" >&2; exit 1 ;;
esac

lychee "${args[@]}" "${inputs[@]}"

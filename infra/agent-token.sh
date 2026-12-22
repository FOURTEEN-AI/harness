#!/usr/bin/env bash
# The OAuth token of Claude Code (secret CLAUDE_CODE_OAUTH_TOKEN) expires, and nothing but a failed run
# of the agent would show it. Its date cannot be read from the token, so a human writes it into the
# repository variable CLAUDE_CODE_OAUTH_TOKEN_EXPIRES (YYYY-MM-DD) with every new token. Only reports: a
# line "- ..." from 30 days before, and when the date is missing or no date.
# Needs: HAS_TOKEN (true when the secret is set), EXPIRES. For the tests: TODAY.
set -euo pipefail
[ "${HAS_TOKEN:-}" = true ] || exit 0
variable=CLAUDE_CODE_OAUTH_TOKEN_EXPIRES
if [ -z "${EXPIRES:-}" ]; then
  echo "- the repository variable $variable is not set: nothing warns before the token of the agents expires"
  exit 0
fi
if ! [[ $EXPIRES =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || ! expires=$(date -u -d "$EXPIRES" +%s 2> /dev/null); then
  echo "- the repository variable $variable is no date (YYYY-MM-DD): $EXPIRES"
  exit 0
fi
days=$(((expires - $(date -u -d "${TODAY:-today 00:00}" +%s)) / 86400))
if [ "$days" -le 0 ]; then
  echo "- the OAuth token of the agents expired on $EXPIRES: make a new one (claude setup-token), set CLAUDE_CODE_OAUTH_TOKEN in the environment agent and $variable"
elif [ "$days" -le 30 ]; then
  echo "- the OAuth token of the agents expires in $days days, on $EXPIRES: make a new one (claude setup-token), set CLAUDE_CODE_OAUTH_TOKEN in the environment agent and $variable"
fi

#!/usr/bin/env bash
# A GitHub App of the agents is as .github/apps/<name>.json says. The permissions of an App can only
# be changed in the settings of the organization, so this only reports: one line "- ..." per
# difference on stdout, nothing when all is right.
#   - the permissions and events of the App are those of the manifest
#   - it is installed once, in the organization of the repository, for selected repositories, with
#     the same permissions (an installation keeps the old ones until the organization accepts new ones)
#   - its token sees this repository and no other
#   - it is private: nobody can see it without its key
# A private App is visible only to itself, so the calls go with a JWT of its key and a token of its
# installation, which is revoked at the end.
# Without APP_ID or APP_KEY it reports that the App is not set up.
# `github-app.sh link` only prints the link with which an owner of the organization creates the App from the
# manifest (.github/apps/README.md); it needs no key.
# Needs: APP_ID, APP_KEY (the private key, PEM), GH_REPO. Parameter: MANIFEST.
# Exit 1 when the App cannot be asked.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${GH_REPO:?}"
MANIFEST=${MANIFEST:-.github/apps/author.json}
API=${GITHUB_API:-https://api.github.com}
owner=${GH_REPO%%/*}
name=$(jq -r .name "$MANIFEST")
wanted_permissions=$(jq -cS .default_permissions "$MANIFEST")
wanted_events=$(jq -c '.default_events | sort' "$MANIFEST")

if [ "${1:-}" = link ]; then
  jq -r --arg owner "$owner" '
    ({name, description, url, public, webhook_active: .hook_attributes.active} + .default_permissions
      | to_entries | map("\(.key)=\(.value | tostring | @uri)")) + [.default_events[] | "events[]=\(.)"]
    | "https://github.com/organizations/\($owner)/settings/apps/new?" + join("&")' "$MANIFEST"
  exit 0
fi

b64() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
jwt() {
  local now header payload
  now=$(date +%s)
  header=$(printf '{"alg":"RS256","typ":"JWT"}' | b64)
  payload=$(printf '{"iat":%d,"exp":%d,"iss":"%s"}' $((now - 60)) $((now + 540)) "$APP_ID" | b64)
  # The key comes through a pipe, never a file or a command line.
  printf '%s.%s.%s' "$header" "$payload" \
    "$(printf '%s.%s' "$header" "$payload" | openssl dgst -sha256 -sign <(printf '%s\n' "$APP_KEY") | b64)"
}
api() {  # api <token> <method> <path>
  curl -fsS -X "$2" -H "Authorization: Bearer $1" -H "Accept: application/vnd.github+json" "$API$3"
}
drift() { echo "- the GitHub App $name: $*"; }

if [ -z "${APP_ID:-}" ] || [ -z "${APP_KEY:-}" ]; then
  drift "it is not set up, the secrets with its id and key are missing (.github/apps/README.md)"
  exit 0
fi
if curl -fsS "$API/apps/$name" > /dev/null 2>&1; then drift "it is public"; fi

token=$(jwt)
app=$(api "$token" GET /app) || { echo "the GitHub App $APP_ID cannot be asked (key or id wrong?)" >&2; exit 1; }
[ "$(jq -r .slug <<< "$app")" = "$name" ] || drift "the key belongs to the App $(jq -r .slug <<< "$app"), not to $name"
[ "$(jq -r .owner.login <<< "$app")" = "$owner" ] || drift "it belongs to $(jq -r .owner.login <<< "$app"), not to $owner"
[ "$(jq -cS .permissions <<< "$app")" = "$wanted_permissions" ] \
  || drift "its permissions are $(jq -cS .permissions <<< "$app"), $MANIFEST says $wanted_permissions"
[ "$(jq -c '.events | sort' <<< "$app")" = "$wanted_events" ] \
  || drift "its events are $(jq -c '.events | sort' <<< "$app"), $MANIFEST says $wanted_events"

installations=$(api "$token" GET /app/installations) || { echo "the installations of $name cannot be read" >&2; exit 1; }
if [ "$(jq length <<< "$installations")" -ne 1 ]; then
  drift "it is installed $(jq length <<< "$installations") times ($(jq -r '[.[].account.login] | join(", ")' <<< "$installations")), not once in $owner"
  exit 0
fi
installation=$(jq '.[0]' <<< "$installations")
[ "$(jq -r .account.login <<< "$installation")" = "$owner" ] || drift "it is installed in $(jq -r .account.login <<< "$installation"), not in $owner"
[ "$(jq -r .repository_selection <<< "$installation")" = selected ] \
  || drift "its installation is for $(jq -r .repository_selection <<< "$installation") repositories, not for selected ones"
[ "$(jq -cS .permissions <<< "$installation")" = "$wanted_permissions" ] \
  || drift "its installation has the permissions $(jq -cS .permissions <<< "$installation") (accept the new ones in the settings of $owner)"

# Never printed, and revoked at the end.
access=$(api "$token" POST "/app/installations/$(jq -r .id <<< "$installation")/access_tokens" | jq -r .token) \
  || { echo "no token of the installation of $name" >&2; exit 1; }
trap 'api "$access" DELETE /installation/token > /dev/null 2>&1 || true' EXIT
repos=$(api "$access" GET "/installation/repositories?per_page=100" | jq -c '[.repositories[].full_name] | sort') \
  || { echo "the repositories of $name cannot be read" >&2; exit 1; }
[ "$repos" = "[\"$GH_REPO\"]" ] || drift "its token sees $repos, not only $GH_REPO"

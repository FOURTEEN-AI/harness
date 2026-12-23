#!/usr/bin/env bash
# Test of .github/dast-pages.sh: it lists every HTML file that the jar serves, and fails for pages that
# it cannot list. Needs zip, unzip and jq; no Docker.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT

failed=0
check() { # name, ok|fail
  if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi
}
fixture() { # files of the jar below BOOT-INF/classes; a frontend without routing
  rm -rf "${T:?}/jar" "$T/app.jar" "$T/frontend"
  mkdir -p "$T/jar" "$T/frontend/src"
  local f
  for f in "$@"; do
    mkdir -p "$T/jar/BOOT-INF/classes/$(dirname "$f")"
    echo x > "$T/jar/BOOT-INF/classes/$f"
  done
  (cd "$T/jar" && zip -qr "$T/app.jar" .)
  echo '{"dependencies":{"react":"1"}}' > "$T/frontend/package.json"
  echo 'export const a = 1;' > "$T/frontend/src/App.tsx"
}
run() { "$root/.github/dast-pages.sh" "$T/app.jar" "$T/frontend" > "$T/out" 2> "$T/err"; }
lists() { # name, expected output
  run && [ "$(cat "$T/out")" = "$2" ] && check "$1" ok || check "$1" fail
}
refuses() { # name, text of the message
  ! run && [ ! -s "$T/out" ] && grep -q "$2" "$T/err" && check "$1" ok || check "$1" fail
}

fixture static/index.html static/assets/a.js
lists "the page of the root" "/"

fixture static/index.html static/help.html public/admin/index.html static/assets/a.js other/no.html
lists "every HTML file that is served, and no other file" $'/\n/admin/index.html\n/help.html'

fixture static/assets/a.js
refuses "a jar without a page" "no HTML file"

fixture static/index.html
echo '{"dependencies":{"react-router-dom":"1"}}' > "$T/frontend/package.json"
refuses "a router" "react-router-dom"

for code in 'history.pushState({}, "", "/b");' 'if (window.location.hash === "#b") show();' 'addEventListener("popstate", f);'; do
  fixture static/index.html
  echo "$code" > "$T/frontend/src/b.ts"
  refuses "routing by hand: $code" "b.ts:1:"
done

fixture static/index.html
echo 'history.pushState({}, "", "/b");' > "$T/frontend/src/b.test.ts"
lists "a test of the frontend is not a page" "/"

fixture static/index.html templates/mail.html
refuses "a template of the server" "templates/mail.html"

exit $failed

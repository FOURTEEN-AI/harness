#!/usr/bin/env bash
# Prints the path of every page of the frontend, one per line; the DOM XSS scan of .github/dast.sh
# opens them all. The pages are the HTML files that Spring Boot serves from the jar, so a new HTML
# file is scanned without a change here.
# Pages that exist only in code cannot be read from the jar. So it fails when it finds some: routes in
# the script of the frontend (a router, the history API, the address of the page) or templates that
# the server renders. Whoever adds them teaches this script how to list them.
#   dast-pages.sh [jar] [frontend directory]
set -euo pipefail
cd "$(dirname "$0")/.."
jar=${1:-build/libs/notes.jar}
frontend=${2:-frontend}
for f in "$jar" "$frontend/package.json" "$frontend/src"; do
  [ -e "$f" ] || { echo "dast-pages: $f is missing" >&2; exit 1; }
done

failed=0
unknown() { # what was found, where
  echo "dast-pages: $1:" >&2
  while IFS= read -r line; do echo "  $line" >&2; done <<< "$2"
  failed=1
}

files=$(unzip -Z1 "$jar")

routers=$(jq -r '.dependencies // {} | keys[] | select(test("rout(er|ing)|wouter|navigation"; "i"))' "$frontend/package.json")
[ -z "$routers" ] || unknown "the frontend has a router" "$routers"

routing='history\.(push|replace)State|popstate|hashchange|navigation\.navigate|location\.(hash|pathname|search|href|assign|replace)\b'
code=$(grep -rnE "$routing" "$frontend/src" --include='*.ts' --include='*.tsx' --include='*.js' --include='*.jsx' \
  --exclude='*.test.*') || [ $? -eq 1 ]
[ -z "$code" ] || unknown "the frontend reads or changes the address of the page" "$code"

templates=$(grep -E '^BOOT-INF/classes/templates/.*[^/]$' <<< "$files") || true
[ -z "$templates" ] || unknown "the server renders templates" "$templates"

if [ "$failed" -ne 0 ]; then
  echo "dast-pages: the DOM XSS scan would miss these pages. Teach .github/dast-pages.sh to list them." >&2
  exit 1
fi

# The four directories that Spring Boot serves. Only the index.html of the root has the address of its
# directory (the welcome page); Spring Boot answers /admin/ with 404, so that page is /admin/index.html.
pages=$(sed -nE 's#^BOOT-INF/classes/(static|public|resources|META-INF/resources)(/.*\.html?)$#\2#p' <<< "$files" \
  | sed -E 's#^/index\.html$#/#' | LC_ALL=C sort -u)
[ -n "$pages" ] || { echo "dast-pages: no HTML file in $jar" >&2; exit 1; }
echo "$pages"

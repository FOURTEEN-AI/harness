#!/usr/bin/env bash
# Test of .github/fossa-ignore.sh with a stub for curl (no network, no FOSSA): which of the active
# issues the script ignores. A new version of an accepted package with the same licence is
# ignored; a new licence, a package with a longer name and a licence with a longer name are not.
# Needs jq.
set -uo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir "$T/bin"

# GET: the canned issues. PUT: records the URL.
cat > "$T/bin/curl" <<'S'
#!/usr/bin/env bash
case " $* " in
  *" PUT "*) for a in "$@"; do case "$a" in http*) echo "$a" >> "$STUB_PUTS" ;; esac; done; echo '{"count":1}' ;;
  *) cat "$STUB_ISSUES" ;;
esac
S
chmod +x "$T/bin/curl"

cat > "$T/issues.json" <<'J'
{"issues":[
 {"id":1,"package":"org.apache.tomcat.embed:tomcat-embed-core","version":"11.0.32","license":"EPL-2.0"},
 {"id":2,"package":"org.apache.tomcat.embed:tomcat-embed-core","version":"11.0.32","license":"MPL-1.1"},
 {"id":3,"package":"org.apache.tomcat.embed:tomcat-embed-core-extra","version":"1.0","license":"EPL-2.0"},
 {"id":4,"package":"ch.qos.logback:logback-core","version":"1.6.8","license":"EPL-2.0-or-later"},
 {"id":5,"package":"ch.qos.logback:logback-core","version":"1.6.8","license":"LGPL-2.1-only"}
]}
J
printf '%s\t%s\t%s\n' \
  'org.apache.tomcat.embed:tomcat-embed-core@11.0.30' 'EPL-2.0' 'reason' \
  'ch.qos.logback:logback-core@1.6.8' 'GPL-2.1-only' 'reason' > "$T/accepted.tsv"

failed=0
check() { if [ "$2" = ok ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

run() {
  : > "$T/puts"
  PATH="$T/bin:$PATH" STUB_ISSUES="$T/issues.json" STUB_PUTS="$T/puts" FOSSA_API_TOKEN=x \
    REVISION=abc ACCEPTED="$T/accepted.tsv" "$root/.github/fossa-ignore.sh" "$@" > "$T/out" 2>&1
}

run
ignored=$(grep -o 'ids\[0\]=[0-9]*' "$T/puts" | sort | tr '\n' ' ')
name="only issue 1 is ignored: a new version with the same licence"
[ "$ignored" = "ids[0]=1 " ] && check "$name" ok || { cat "$T/out"; check "$name" fail; }

name="the output says that the version was carried over"
grep -q "carried over" "$T/out" && check "$name" ok || check "$name" fail

run --dry-run
name="--dry-run ignores nothing"
[ ! -s "$T/puts" ] && grep -q "ignore 1 issue" "$T/out" && check "$name" ok || check "$name" fail

exit $failed

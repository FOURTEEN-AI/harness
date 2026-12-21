#!/usr/bin/env bash
# Tests of the scripts in infra/ against fake flyctl, gh and curl: which
# calls a script makes for a given state of Fly, GitHub and IONOS. No secrets, no network.
# The answers are the JSON that the real tools gave when the scripts were written, so a change of
# their format is caught only by the integration test (infra/test/integration.sh).
set -uo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
failed=0

setup() {
  T=$(mktemp -d); CALLS=$T/calls; RESPONSES=$T/responses; : > "$CALLS"; : > "$RESPONSES"; n=0
  export FLYCTL_RETRY_DELAY=0 CALLS RESPONSES REPORT=$T/report PATH="$root/infra/test/stubs:$PATH"
  export FLY_ORG=o APP=notes-test LOGIN_NAME=n LOGIN_PASSWORD=p DOMAIN=
}
# on <tool> <glob over the arguments> <output | FAIL>
on() { n=$((n + 1)); if [ "$3" = FAIL ] || [ "$3" = FAIL401 ]; then f=$3; else f=$T/r$n; printf '%s\n' "$3" > "$f"; fi; printf '%s\t%s\t%s\n' "$1" "$2" "$f" >> "$RESPONSES"; }
called() { grep -qE -- "$1" "$CALLS" || { echo "  expected a call: $1"; echo "  calls:"; sed 's/^/    /' "$CALLS"; return 1; }; }
not_called() { ! grep -qE -- "$1" "$CALLS" || { echo "  unexpected call: $1"; grep -E -- "$1" "$CALLS" | sed 's/^/    /'; return 1; }; }
writes='apps create|postgres create|machine update|machines destroy|postgres attach|certs add'

# A production that is as it should be.
healthy() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","config":{"guest":{"memory_mb":512}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1","snapshot_retention":30}]'
  on flyctl 'secrets list*' '[{"Name":"DATABASE_URL"},{"Name":"SPRING_SECURITY_USER_NAME"},{"Name":"SPRING_SECURITY_USER_PASSWORD"}]'
  on flyctl 'machines list --app notes-test *' '[{"id":"a","created_at":"2026-01-01T00:00:00Z"}]'
}

t_flyctl_is_repeated_after_a_401_and_not_after_another_error() {
  source "$root/infra/lib.sh"
  on flyctl 'apps list*' FAIL
  flyctl apps list > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  [ "$(grep -c 'apps list' "$CALLS")" -eq 1 ] || { echo "  repeated after a plain failure"; return 1; }
  : > "$CALLS"; : > "$RESPONSES"; on flyctl 'apps list*' FAIL401
  flyctl apps list > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  [ "$(grep -c 'apps list' "$CALLS")" -eq 3 ] || { echo "  not repeated three times: $(cat "$CALLS")"; return 1; }
}

t_scripts_are_executable() { for f in "$root"/infra/*.sh "$root"/infra/test/*.sh; do [ -x "$f" ] || { echo "  not executable: $f"; return 1; }; done; }

t_reconcile_changes_nothing_when_all_is_right() {
  healthy; "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called "$writes" && [ ! -s "$REPORT" ] || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_reports_a_postgres_version_that_production_does_not_run_as_the_file_says() {
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) 17.2 (Ubuntu)'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called "$writes" && grep -q 'runs PostgreSQL 17, infra/postgres/production says' "$REPORT" || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_repairs_memory_and_extra_machine() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","config":{"guest":{"memory_mb":256}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1","snapshot_retention":30}]'
  on flyctl 'secrets list*' '[{"Name":"DATABASE_URL"},{"Name":"SPRING_SECURITY_USER_NAME"},{"Name":"SPRING_SECURITY_USER_PASSWORD"}]'
  on flyctl 'machines list --app notes-test --json' '[{"id":"b","created_at":"2026-02-01T00:00:00Z"},{"id":"a","created_at":"2026-01-01T00:00:00Z"}]'
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called 'machine update m1 --app notes-test-db --vm-memory 512' && called 'machines destroy b --app notes-test --force' \
    && not_called 'machines destroy a ' && [ "$(wc -l < "$REPORT")" -eq 2 ]
}

t_reconcile_reports_a_missing_secret_and_a_wrong_retention() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","config":{"guest":{"memory_mb":512}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'machines list --app notes-test *' '[{"id":"a","created_at":"2026-01-01T00:00:00Z"}]'
  on flyctl 'volumes list*' '[{"id":"vol1","snapshot_retention":5}]'
  on flyctl 'secrets list*' '[{"Name":"DATABASE_URL"},{"Name":"SPRING_SECURITY_USER_NAME"}]'
  "$root/infra/reconcile.sh" > /dev/null || return 1
  grep -q 'SPRING_SECURITY_USER_PASSWORD was not set' "$REPORT" && grep -q 'snapshot retention' "$REPORT" && [ "$(wc -l < "$REPORT")" -eq 2 ] \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_builds_from_nothing_and_does_not_print_the_database_url() {
  on flyctl 'apps list*' '[]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","config":{"guest":{"memory_mb":256}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1"}]'
  on flyctl 'secrets list*' '[]'
  on flyctl 'machines list --app notes-test --json' '[]'
  on flyctl 'postgres attach*' 'DATABASE_URL=postgres://user:secret@host:5432/db'
  on flyctl 'postgres create*' 'Username: postgres Password: secret'
  out=$("$root/infra/reconcile.sh" 2>&1) || { echo "$out"; return 1; }
  called 'apps create notes-test --org o' && called 'postgres create --name notes-test-db' && called 'postgres attach notes-test-db --app notes-test' \
    && called 'machine update m1' && called 'volumes update vol1 --app notes-test-db --scheduled-snapshots --snapshot-retention 30' \
    && called 'secrets set --app notes-test --stage' || return 1
  ! grep -q 'secret' <<< "$out" || { echo "  the output holds a secret: $out"; return 1; }
}

t_reconcile_stops_when_flyctl_fails_instead_of_creating() {
  on flyctl 'apps list*' FAIL
  "$root/infra/reconcile.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'apps create|postgres create'
}

t_reconcile_removes_an_old_scratch_and_leaves_a_running_one() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"},{"Name":"notes-test-restore-1-1"},{"Name":"notes-test-restore-2-1"},{"Name":"notes-test-restore-3-1"},{"Name":"notes-test-restorex"}]'
  on flyctl 'machines list --app notes-test-restore-1-1 *' '[{"id":"s1","created_at":"2026-01-01T00:00:00.123Z"}]'
  on flyctl 'machines list --app notes-test-restore-2-1 *' "[{\"id\":\"s2\",\"created_at\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}]"
  on flyctl 'machines list --app notes-test-restore-3-1 *' '[]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","config":{"guest":{"memory_mb":512}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1","snapshot_retention":30}]'
  on flyctl 'secrets list*' '[{"Name":"DATABASE_URL"},{"Name":"SPRING_SECURITY_USER_NAME"},{"Name":"SPRING_SECURITY_USER_PASSWORD"}]'
  on flyctl 'machines list --app notes-test *' '[{"id":"a","created_at":"2026-01-01T00:00:00Z"}]'
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called 'apps destroy notes-test-restore-1-1 --yes' && not_called 'apps destroy notes-test-restore-[23]-1' \
    && not_called 'apps destroy notes-test-restorex' && grep -q 'left-over scratch database notes-test-restore-1-1' "$REPORT" \
    && grep -q 'notes-test-restore-3-1 has no machine' "$REPORT" && [ "$(wc -l < "$REPORT")" -eq 2 ] \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_adds_the_certificate() {
  healthy; on flyctl 'certs list*' '[]'; export DOMAIN=notes.example.com
  curl_ok=$T/bin; mkdir "$curl_ok"; printf '#!/bin/sh\n' > "$curl_ok/dns.sh"
  # dns.sh is not under test here: the fake curl answers a zone with the record in place
  on curl '*/dns/v1/zones' '[{"id":"z1","name":"example.com"}]'
  on curl '*/dns/v1/zones/z1' '{"records":[{"id":"r1","name":"notes.example.com","type":"CNAME","content":"notes-test.fly.dev."}]}'
  export IONOS_API_KEY=k
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called 'certs add notes.example.com --app notes-test'
}

t_github_sets_a_missing_required_check_and_keeps_strict() {
  export GH_TOKEN=t GH_REPO=r/r
  on gh 'api repos/*required_status_checks' '{"strict":true,"contexts":["build"]}'
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PATCH repos/r/r/branches/main/protection/required_status_checks --input -' && grep -q '"strict":true' "$CALLS.stdin" \
    && grep -q '"smells"' "$CALLS.stdin" && grep -q '^changed:' <<< "$out"
}

t_github_changes_nothing_when_the_checks_are_right() {
  export GH_TOKEN=t GH_REPO=r/r
  on gh 'api repos/*required_status_checks' "{\"strict\":false,\"contexts\":[\"analyze (javascript-typescript)\",\"analyze (java-kotlin)\",\"smells\",\"build\",\"secret-scan\",\"policy\",\"license-scan\",\"image-scan\",\"harness-integrity\",\"dast\",\"commit-messages\"]}"
  out=$("$root/infra/github.sh") || return 1
  not_called 'PATCH' && [ -z "$out" ]
}

dns_env() { export IONOS_API_KEY=k DOMAIN=notes.example.com TARGET=notes-test.fly.dev GH_REPO=r/r GH_TOKEN=t; on curl '*/dns/v1/zones' '[{"id":"z1","name":"other.org"},{"id":"z2","name":"example.com"}]'; }
t_dns_creates_the_record() {
  dns_env; on curl '*/dns/v1/zones/z2' '{"records":[{"id":"x","name":"www.example.com","type":"A","content":"1.2.3.4"}]}'
  out=$("$root/infra/dns.sh") || return 1
  called '-X POST .*zones/z2/records -d \[\{"name":"notes.example.com","type":"CNAME","content":"notes-test.fly.dev"' && grep -q '^changed' <<< "$out"
}
t_dns_changes_a_wrong_record() {
  dns_env; on curl '*/dns/v1/zones/z2' '{"records":[{"id":"r1","name":"notes.example.com","type":"CNAME","content":"old.fly.dev."}]}'
  out=$("$root/infra/dns.sh") || return 1
  called '-X PUT .*zones/z2/records/r1 -d' && not_called 'POST' && grep -q '^changed' <<< "$out"
}
t_dns_leaves_a_right_record_alone() {
  dns_env; on curl '*/dns/v1/zones/z2' '{"records":[{"id":"r1","name":"notes.example.com","type":"CNAME","content":"notes-test.fly.dev."}]}'
  out=$("$root/infra/dns.sh") || return 1
  not_called '-X (POST|PUT|DELETE)' && [ -z "$out" ]
}
t_dns_refuses_another_record_type() {
  dns_env; on curl '*/dns/v1/zones/z2' '{"records":[{"id":"r1","name":"notes.example.com","type":"A","content":"1.2.3.4"}]}'
  "$root/infra/dns.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called '-X (POST|PUT|DELETE)'
}
t_dns_stops_when_ionos_fails() {
  dns_env; : > "$RESPONSES"; on curl '*' FAIL
  "$root/infra/dns.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called '-X'
}

restore_env() {
  on flyctl 'apps list*' '[{"Name":"notes-test-db"},{"Name":"notes-test-restore"}]'
  on flyctl 'volumes list*' '[{"id":"vol1"}]'
  on flyctl 'volumes snapshots list vol1 --app notes-test-db*' '[{"id":"old","status":"created","created_at":"2026-01-01T00:00:00Z"},{"id":"new","status":"created","created_at":"2026-02-01T00:00:00Z"},{"id":"pending","status":"running","created_at":"0001-01-01T00:00:00Z"}]'
}
t_restore_uses_the_latest_finished_snapshot_and_removes_the_scratch() {
  restore_env; on flyctl '*select count*' 3
  "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'postgres create --name notes-test-restore .*--snapshot-id new' && called 'apps destroy notes-test-restore --yes' \
    && not_called 'proxy|docker'
}
t_restore_fails_on_an_empty_table_and_still_removes_the_scratch() {
  restore_env; on flyctl '*select count*' 0
  "$root/infra/restore-check.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  called 'apps destroy notes-test-restore --yes'
}
t_restore_stops_the_agent_of_flyctl_and_leaves_no_home_of_it() {
  restore_env; on flyctl '*select count*' 3
  "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'flyctl agent stop' || return 1
  [ "$(sort -u "$CALLS.home" | wc -l)" -eq 1 ] || { echo "  flyctl ran with more than one home: $(sort -u "$CALLS.home")"; return 1; }
  home=$(head -1 "$CALLS.home")
  [ "$home" != "$HOME" ] || { echo "  flyctl ran in the home of the user"; return 1; }
  [ ! -e "$home" ] || { echo "  the home of flyctl is still there: $home"; return 1; }
}
t_restore_dumps_the_copy_before_the_scratch_is_removed() {
  restore_env; on flyctl '*select count*' 3; on flyctl 'ssh console*OPERATOR_PASSWORD*' secret; on docker '*pg_dump*' DUMPDATA
  DUMP=$T/copy.dump PROXY_TRIES=0 "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'proxy 15432:5432 --app notes-test-restore' && called "docker run --rm --network host -e PGPASSWORD $(source "$root/infra/lib.sh"; postgres_image) pg_dump .*--dbname notes_test" \
    && called 'apps destroy notes-test-restore --yes' && grep -qx DUMPDATA "$T/copy.dump" || return 1
  [ "$(grep -nE 'pg_dump' "$CALLS" | cut -d: -f1)" -lt "$(grep -nE 'apps destroy' "$CALLS" | tail -1 | cut -d: -f1)" ] || { echo "  dumped after the scratch was removed"; return 1; }
  not_called 'secret'
}
t_restore_of_the_deploy_does_not_need_notes_but_still_dumps() {
  restore_env; on flyctl '*select count*' 0; on flyctl 'ssh console*OPERATOR_PASSWORD*' secret
  DUMP=$T/copy.dump SKIP_NOTE_COUNT=1 PROXY_TRIES=0 "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'pg_dump'
}
migrate() { printf 'DUMPDATA\n' > "$T/copy.dump"; READY_TRIES=1 GRADLEW="$root/infra/test/stubs/gradlew" "$root/infra/migrate-check.sh" "$T/copy.dump" notes_test; }
t_migrate_loads_the_dump_into_a_local_postgres_and_runs_the_test_without_a_token() {
  FLY_API_TOKEN=token GH_TOKEN=gh migrate > /dev/null || return 1
  called 'docker run -d --rm --name migrate-check-[0-9]+ -p 127.0.0.1:15433:5432' && called 'docker exec migrate-check-[0-9]+ createdb --username postgres notes_test' \
    && called 'exec -i migrate-check-[0-9]+ pg_restore .*--no-owner --no-privileges --exit-on-error --dbname notes_test' || return 1
  called 'gradlew cleanTest test --no-daemon --no-build-cache -x processResources' && called 'gradlew .*--tests \*MigrationOnProductionCopyTest' || return 1
  grep -qx 'MIGRATION_COPY_URL=jdbc:postgresql://127.0.0.1:15433/notes_test' "$CALLS.env" || { echo "  wrong url: $(grep URL "$CALLS.env")"; return 1; }
  grep -qE '^MIGRATION_COPY_PASSWORD=[0-9a-f]{32}$' "$CALLS.env" || { echo "  no password"; return 1; }
  ! grep -qE '^(FLY_API_TOKEN|FLY_ORG|GH_TOKEN)=' "$CALLS.env" || { echo "  a token reached Gradle"; return 1; }
  grep -qx 'MIGRATION_COPY_LOCATIONS=filesystem:src/main/resources/de/fourteen/notes/\*/migration' "$CALLS.env" || { echo "  no locations"; return 1; }
  called 'docker rm -f migrate-check-'
}
t_migrate_fails_and_removes_the_postgres_when_the_migrations_fail() {
  GRADLEW_FAILS=1 migrate > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  called 'docker rm -f migrate-check-'
}
t_migrate_stops_before_gradle_when_the_restore_fails() {
  on docker 'exec -i *pg_restore*' FAIL
  migrate > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called gradlew && called 'docker rm -f migrate-check-'
}
t_migrate_needs_a_dump() {
  READY_TRIES=1 GRADLEW="$root/infra/test/stubs/gradlew" "$root/infra/migrate-check.sh" "$T/none.dump" notes_test > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'docker|gradlew'
}
t_restore_fails_when_the_count_is_no_number() {
  restore_env; on flyctl '*select count*' 'ERROR:  relation "note" does not exist'
  "$root/infra/restore-check.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  called 'apps destroy notes-test-restore --yes'
}
t_restore_stops_the_agent_even_when_the_scratch_cannot_be_removed() {
  restore_env; on flyctl 'apps destroy*' FAIL; on flyctl '*select count*' 3
  out=$("$root/infra/restore-check.sh" 2>&1) && { echo "  exited 0"; return 1; }
  grep -q 'could not remove the scratch database notes-test-restore' <<< "$out" || { echo "  no message: $out"; return 1; }
  called 'flyctl agent stop' && [ ! -e "$(head -1 "$CALLS.home")" ] || { echo "  the home of flyctl is still there"; return 1; }
}
t_restore_uses_the_scratch_name_it_is_given() {
  restore_env; on flyctl '*select count*' 3
  SCRATCH=notes-test-restore-42-1 "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'postgres create --name notes-test-restore-42-1 ' && not_called 'apps destroy notes-test-restore --yes'
}
t_restore_fails_without_a_snapshot() {
  restore_env; : > "$RESPONSES"; on flyctl 'volumes list*' '[{"id":"vol1"}]'; on flyctl 'apps list*' '[{"Name":"notes-test-db"}]'; on flyctl 'volumes snapshots list*' '[]'
  "$root/infra/restore-check.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'postgres create'
}

for t in $(declare -F | awk '{print $3}' | grep '^t_'); do
  setup
  if out=$( ( "$t" ) 2>&1 ); then echo "ok    $t"; else echo "FAIL  $t"; [ -z "$out" ] || sed 's/^/      /' <<< "$out"; failed=$((failed + 1)); fi
  rm -rf "$T"
done
[ "$failed" -eq 0 ] || { echo "$failed failed"; exit 1; }

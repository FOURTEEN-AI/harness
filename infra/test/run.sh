#!/usr/bin/env bash
# Tests of the scripts in infra/ against fake flyctl, gh and curl: which
# calls a script makes for a given state of Fly, GitHub and IONOS. No secrets, no network.
# The answers are the JSON that the real tools gave when the scripts were written, so a change of
# their format is caught only by the integration test (infra/test/integration.sh).
set -uo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
failed=0
memory=$(source "$root/infra/lib.sh"; postgres_memory) || exit 1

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
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Type":"v6"},{"Address":"66.0.0.1","Type":"shared_v4"}]'
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started","config":{"guest":{"memory_mb":'"$memory"'}}}]'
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

t_the_memory_of_the_database_is_the_one_of_the_service_db_in_compose_yaml() {
  mkdir -p "$T/infra"; cp "$root/infra/lib.sh" "$T/infra/"; source "$T/infra/lib.sh"
  printf 'services:\n  app:\n    mem_limit: 1024m\n  db:\n    # a comment\n    mem_limit: 768m\n  other:\n    mem_limit: 128m\n' > "$T/compose.yaml"
  [ "$(postgres_memory)" = 768 ] || { echo "  read: $(postgres_memory)"; return 1; }
  for limit in '' 'mem_limit: 1g'; do
    printf 'services:\n  app:\n    mem_limit: 1024m\n  db:\n    build: x\n    %s\n' "$limit" > "$T/compose.yaml"
    if postgres_memory > /dev/null 2>&1; then echo "  accepted: '$limit'"; return 1; fi
  done
}

t_scripts_are_executable() { for f in "$root"/infra/*.sh "$root"/infra/test/*.sh; do [ -x "$f" ] || { echo "  not executable: $f"; return 1; }; done; }

t_reconcile_changes_nothing_when_all_is_right() {
  healthy; "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called "$writes" && [ ! -s "$REPORT" ] || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_reports_a_newer_postgres_version_than_the_file_says_and_does_not_downgrade() {
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) 99.2 (Ubuntu)'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called "$writes|postgres-upgrade" && grep -q 'runs PostgreSQL 99, infra/postgres/production says .*no downgrade' "$REPORT" \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}

t_reconcile_repairs_memory_and_extra_machine() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Type":"v6"},{"Address":"66.0.0.1","Type":"shared_v4"}]'
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started","config":{"guest":{"memory_mb":'"$((memory + 256))"'}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1","snapshot_retention":30}]'
  on flyctl 'secrets list*' '[{"Name":"DATABASE_URL"},{"Name":"SPRING_SECURITY_USER_NAME"},{"Name":"SPRING_SECURITY_USER_PASSWORD"}]'
  on flyctl 'machines list --app notes-test --json' '[{"id":"b","created_at":"2026-02-01T00:00:00Z"},{"id":"a","created_at":"2026-01-01T00:00:00Z"}]'
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called "machine update m1 --app notes-test-db --vm-memory $memory" && called 'machines destroy b --app notes-test --force' \
    && not_called 'machines destroy a ' && [ "$(wc -l < "$REPORT")" -eq 2 ]
}

t_reconcile_reports_a_missing_secret_and_a_wrong_retention() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Type":"v6"},{"Address":"66.0.0.1","Type":"shared_v4"}]'
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started","config":{"guest":{"memory_mb":'"$memory"'}}}]'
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
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started","config":{"guest":{"memory_mb":'"$((memory + 256))"'}}}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) '"$(source "$root/infra/lib.sh"; postgres_production_major)"'.6 (Ubuntu)'
  on flyctl 'volumes list*' '[{"id":"vol1"}]'
  on flyctl 'secrets list*' '[]'
  on flyctl 'machines list --app notes-test --json' '[]'
  on flyctl 'postgres attach*' 'DATABASE_URL=postgres://user:secret@host:5432/db'
  on flyctl 'postgres create*' 'Username: postgres Password: secret'
  out=$("$root/infra/reconcile.sh" 2>&1) || { echo "$out"; return 1; }
  called 'apps create notes-test --org o' && called "postgres create --name notes-test-db .*--vm-memory $memory" && called 'postgres attach notes-test-db --app notes-test' \
    && called 'machine update m1' && called 'volumes update vol1 --app notes-test-db --scheduled-snapshots --snapshot-retention 30' \
    && called 'secrets set --app notes-test --stage' || return 1
  ! grep -q 'secret' <<< "$out" || { echo "  the output holds a secret: $out"; return 1; }
}

t_reconcile_allocates_the_missing_addresses_and_no_dedicated_ipv4() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"fdaa::1","Type":"private_v6"}]'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called 'ips allocate-v6 --app notes-test' && called 'ips allocate-v4 --shared --app notes-test' \
    && grep -q 'allocated an IPv6 address for notes-test' "$REPORT" && grep -q 'allocated a shared IPv4 address' "$REPORT" \
    && [ "$(wc -l < "$REPORT")" -eq 2 ] || { echo "  report: $(cat "$REPORT")"; return 1; }
}
t_reconcile_allocates_nothing_when_it_does_not_know_the_types_of_the_addresses() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Kind":"public"},{"Address":"66.0.0.1","Kind":"shared"}]'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called 'ips allocate' && grep -q 'could not read the IP addresses of notes-test' "$REPORT" && [ "$(wc -l < "$REPORT")" -eq 1 ] \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}
t_reconcile_keeps_a_dedicated_ipv4() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Type":"v6"},{"Address":"1.2.3.4","Type":"v4"}]'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  not_called 'ips allocate' && [ ! -s "$REPORT" ]
}
t_reconcile_stops_when_flyctl_fails_instead_of_creating() {
  on flyctl 'apps list*' FAIL
  "$root/infra/reconcile.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'apps create|postgres create'
}

t_reconcile_removes_an_old_scratch_and_leaves_a_running_one() {
  on flyctl 'ips list --app notes-test *' '[{"Address":"2a09::1","Type":"v6"},{"Address":"66.0.0.1","Type":"shared_v4"}]'
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"},{"Name":"notes-test-restore-1-1"},{"Name":"notes-test-restore-2-1"},{"Name":"notes-test-restore-3-1"},{"Name":"notes-test-restorex"}]'
  on flyctl 'machines list --app notes-test-restore-1-1 *' '[{"id":"s1","created_at":"2026-01-01T00:00:00.123Z"}]'
  on flyctl 'machines list --app notes-test-restore-2-1 *' "[{\"id\":\"s2\",\"created_at\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}]"
  on flyctl 'machines list --app notes-test-restore-3-1 *' '[]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started","config":{"guest":{"memory_mb":'"$memory"'}}}]'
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

# checks_right [jq]: the required checks as they should be, changed by a jq filter.
checks_right() {
  on gh 'api repos/*required_status_checks' "$(jq -cn '["smells","analyze (javascript-typescript)","analyze (java-kotlin)","build","secret-scan","policy","license-scan","image-scan","harness-integrity","iast","dast","commit-messages","vulnerability-scan"]
    | {strict: false, checks: (map({context: ., app_id: 15368}) + [{context: "adr-review", app_id: 6349923}])} | '"${1:-.}")"
}
environment_right() {
  on gh "api repos/r/r/environments/$1" '{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}'
  on gh "api repos/r/r/environments/$1/deployment-branch-policies" '{"branch_policies":[{"id":1,"name":"main","type":"branch"}]}'
}

repository_right() { on gh 'api repos/r/r' '{"allow_merge_commit":false,"allow_squash_merge":false,"allow_rebase_merge":true,"allow_auto_merge":true}'; }

t_github_sets_a_missing_required_check_and_keeps_strict() {
  export GH_TOKEN=t GH_REPO=r/r
  repository_right
  on gh 'api repos/*required_status_checks' '{"strict":true,"checks":[{"context":"build","app_id":15368}]}'
  environment_right agent; environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PATCH repos/r/r/branches/main/protection/required_status_checks --input -' && grep -q '"strict":true' "$CALLS.stdin" \
    && grep -q '"smells"' "$CALLS.stdin" && grep -q '^changed:' <<< "$out"
}

t_github_changes_nothing_when_the_checks_are_right() {
  export GH_TOKEN=t GH_REPO=r/r
  repository_right
  checks_right
  environment_right agent; environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  not_called 'PATCH' && [ -z "$out" ]
}

t_github_binds_each_check_to_its_app() {
  export GH_TOKEN=t GH_REPO=r/r
  repository_right
  # Any App may set a check without an app_id, so a pull request could set it itself.
  checks_right '(.checks[] | select(.context == "adr-review")).app_id = null'
  environment_right agent; environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PATCH repos/r/r/branches/main/protection/required_status_checks --input -' \
    && grep -q '{"context":"adr-review","app_id":6349923}' "$CALLS.stdin" && grep -q '{"context":"build","app_id":15368}' "$CALLS.stdin"
}

t_github_allows_only_rebase_as_merge_method() {
  export GH_TOKEN=t GH_REPO=r/r
  on gh 'api repos/r/r' '{"allow_merge_commit":true,"allow_squash_merge":true,"allow_rebase_merge":true,"allow_auto_merge":true}'
  checks_right
  environment_right agent; environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PATCH repos/r/r -F allow_merge_commit=false -F allow_squash_merge=false -F allow_rebase_merge=true' \
    && [ "$out" = 'changed: pull requests can only be merged by rebase' ] || { echo "  out: $out"; return 1; }
}

t_github_allows_auto_merge() {
  export GH_TOKEN=t GH_REPO=r/r
  on gh 'api repos/r/r' '{"allow_merge_commit":false,"allow_squash_merge":false,"allow_rebase_merge":true,"allow_auto_merge":false}'
  checks_right
  environment_right agent; environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PATCH repos/r/r -F allow_auto_merge=true' \
    && [ "$out" = 'changed: auto-merge is allowed' ] || { echo "  out: $out"; return 1; }
}

t_github_makes_the_environment_of_the_agents_only_for_main() {
  export GH_TOKEN=t GH_REPO=r/r
  repository_right
  checks_right
  on gh 'api repos/r/r/environments/agent' FAIL
  on gh 'api repos/r/r/environments/agent/deployment-branch-policies' '{"branch_policies":[{"id":5,"name":"feature/*","type":"branch"}]}'
  environment_right production; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PUT repos/r/r/environments/agent --input -' && grep -q '"custom_branch_policies":true' "$CALLS.stdin" \
    && called 'api -X DELETE repos/r/r/environments/agent/deployment-branch-policies/5' \
    && called 'api -X POST repos/r/r/environments/agent/deployment-branch-policies -f name=main -f type=branch' \
    && [ "$(grep -c '^changed:' <<< "$out")" -eq 3 ] || { echo "  out: $out"; return 1; }
}

t_github_makes_the_environment_production_only_for_main() {
  export GH_TOKEN=t GH_REPO=r/r
  repository_right
  checks_right
  on gh 'api repos/r/r/environments/production' FAIL
  on gh 'api repos/r/r/environments/production/deployment-branch-policies' '{"branch_policies":[{"id":5,"name":"feature/*","type":"branch"}]}'
  environment_right agent; environment_right review
  out=$("$root/infra/github.sh") || return 1
  called 'api -X PUT repos/r/r/environments/production --input -' && grep -q '"custom_branch_policies":true' "$CALLS.stdin" \
    && called 'api -X DELETE repos/r/r/environments/production/deployment-branch-policies/5' \
    && called 'api -X POST repos/r/r/environments/production/deployment-branch-policies -f name=main -f type=branch' \
    && [ "$(grep -c '^changed:' <<< "$out")" -eq 3 ] || { echo "  out: $out"; return 1; }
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
  on flyctl 'machines list --app notes-test-db --json' '[{"id":"m1","state":"started"}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) 17.2 (Ubuntu)'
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
  on flyctl 'machines list --app notes-test-db --json' '[{"id":"m1","state":"started"}]'
  on flyctl 'ssh console --app notes-test-db*postgres --version*' 'postgres (PostgreSQL) 17.2 (Ubuntu)'
  out=$("$root/infra/restore-check.sh" 2>&1) && { echo "  exited 0"; return 1; }
  grep -q 'no snapshot of vol1' <<< "$out" || { echo "  $out"; return 1; }
  not_called 'postgres create'
}
t_restore_runs_the_snapshot_on_the_version_of_the_cluster_in_use_not_of_the_file() {
  : > "$RESPONSES"
  on flyctl 'apps list*' '[{"Name":"notes-test-db"},{"Name":"notes-test-db-99"}]'
  on flyctl 'machines list --app notes-test-db --json' '[{"id":"m1","state":"stopped"}]'
  on flyctl 'machines list --app notes-test-db-99 --json' '[{"id":"m2","state":"started"}]'
  on flyctl 'ssh console --app notes-test-db-99*postgres --version*' 'postgres (PostgreSQL) 99.1'
  on flyctl 'volumes list --app notes-test-db-99*' '[{"id":"vol2"}]'
  on flyctl 'volumes snapshots list vol2 --app notes-test-db-99*' '[{"id":"s","status":"created","created_at":"2026-02-01T00:00:00Z"}]'
  on flyctl '*select count*' 3
  "$root/infra/restore-check.sh" > /dev/null || return 1
  called 'postgres create --name notes-test-restore .*--image-ref flyio/postgres-flex:99 .*--snapshot-id s'
}
t_restore_refuses_when_two_clusters_are_started() {
  : > "$RESPONSES"
  on flyctl 'apps list*' '[{"Name":"notes-test-db"},{"Name":"notes-test-db-99"}]'
  on flyctl 'machines list --app notes-test-db*' '[{"id":"m1","state":"started"}]'
  "$root/infra/restore-check.sh" > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'postgres create'
}

# The upgrade of PostgreSQL (postgres-upgrade.sh). The file says $wanted, the cluster in use runs 17.
wanted=$(source "$root/infra/lib.sh"; postgres_production_major)
upgrade_env() {
  export SOURCE=notes-test-db PROXY_TRIES=0 HEALTH_TRIES=2 HEALTH_DELAY=0
  unset GITHUB_ACTIONS  # CI sets it; the test of the masks sets it itself
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"}]'
  on flyctl 'ssh console --app notes-test-db *postgres --version*' 'postgres (PostgreSQL) 17.2'
  on flyctl 'ssh console*OPERATOR_PASSWORD*' operatorsecret
  on flyctl 'machines list --app notes-test --json' '[{"id":"a"}]'
  on flyctl 'machines list --app notes-test-db --json' '[{"id":"m1","state":"started"}]'
  on flyctl "machines list --app notes-test-db-$wanted --json" '[{"id":"m2","state":"started"}]'
  on flyctl "volumes list --app notes-test-db-$wanted*" '[{"id":"vol2"}]'
  on docker '*step=count*--port 15434*' 'public.flyway_schema_history 2
public.note 3'
}
upgrade() { "$root/infra/postgres-upgrade.sh"; }
# The URL that the upgrade writes, as a pattern: user, a password of 48 hex digits, the cluster.
# In pieces, so that the secret scan does not take the pattern for a URL with a password.
url_of() { printf '^DATABASE_URL=%s//notes_test:[0-9a-f]{48}@%s' 'postgres:' "$1"; }
line() { grep -nE -- "$1" "$CALLS" | head -1 | cut -d: -f1; }
t_upgrade_moves_to_a_new_cluster_and_switches_the_app() {
  upgrade_env; on docker '*step=count*--port 15435*' 'public.flyway_schema_history 2
public.note 3'
  out=$(upgrade 2>&1) || { echo "$out"; return 1; }
  called "docker manifest inspect flyio/postgres-flex:$wanted" \
    && called "postgres create --name notes-test-db-$wanted .*--image-ref flyio/postgres-flex:$wanted .*--vm-memory $memory" \
    && called 'step=readonly .*--port 15434' && called 'step=create .*--port 15435' \
    && called 'pg_dump --format custom --dbname notes_test .*--port 15434' \
    && called 'pg_restore --no-owner --no-privileges --role notes_test --exit-on-error --dbname notes_test .*--port 15435' \
    && called 'secrets import --app notes-test' && called 'curl .*https://notes-test.fly.dev/actuator/health' \
    && called 'machine stop m1 --app notes-test-db' && called "volumes snapshots create vol2 --app notes-test-db-$wanted" || return 1
  # Read-only before the dump, the switch after it, the old cluster stops last.
  [ "$(line 'docker pull')" -lt "$(line step=readonly)" ] && [ "$(line step=readonly)" -lt "$(line pg_dump)" ] && [ "$(line pg_dump)" -lt "$(line 'secrets import')" ] \
    && [ "$(line 'secrets import')" -lt "$(line 'machine stop m1')" ] || { echo "  wrong order:"; cat "$CALLS"; return 1; }
  grep -qE "$(url_of "notes-test-db-$wanted")\.flycast:5432/notes_test\?sslmode=disable$" "$CALLS.stdin" \
    || { echo "  wrong DATABASE_URL: $(cat "$CALLS.stdin")"; return 1; }
  ! grep -qE 'operatorsecret|[0-9a-f]{48}' <<< "$out$(cat "$CALLS")" || { echo "  a password is in the output or a command line"; return 1; }
  grep -q "upgraded the Postgres of notes-test from PostgreSQL 17 (notes-test-db) to $wanted" "$REPORT" && not_called 'apps destroy'
}
t_upgrade_masks_the_passwords_in_ci_and_keeps_them_whole() {
  upgrade_env; on docker '*step=count*--port 15435*' 'public.flyway_schema_history 2
public.note 3'
  out=$(GITHUB_ACTIONS=true upgrade 2>&1) || { echo "$out"; return 1; }
  grep -qx '::add-mask::operatorsecret' <<< "$out" && grep -qE '^::add-mask::[0-9a-f]{48}$' <<< "$out" \
    || { echo "  no masks: $out"; return 1; }
  # Exactly one line, the URL: a mask inside a value would add one.
  [ "$(wc -l < "$CALLS.stdin")" -eq 1 ] && ! grep -q 'add-mask' "$CALLS.stdin" || { echo "  stdin: $(cat "$CALLS.stdin")"; return 1; }
  ! grep -q 'add-mask\|operatorsecret' "$CALLS" || { echo "  a password is in a command line"; return 1; }
  # The tools get the password of the cluster whole, not with a mask in it.
  [ -s "$CALLS.pgpassword" ] && ! grep -qvx operatorsecret "$CALLS.pgpassword" \
    || { echo "  passwords of the tools: $(sort -u "$CALLS.pgpassword")"; return 1; }
}
t_upgrade_waits_while_fly_has_no_image_of_the_version() {
  upgrade_env; on docker 'manifest inspect*' FAIL
  upgrade > /dev/null 2>&1; status=$?
  [ "$status" -eq 3 ] || { echo "  exit $status"; return 1; }
  grep -q "flyio/postgres-flex:$wanted does not exist yet" "$REPORT" && not_called 'postgres create|step='
}
t_upgrade_does_not_try_again_while_a_cluster_of_a_failed_switch_is_left() {
  upgrade_env; : > "$RESPONSES"; on flyctl 'apps list*' "[{\"Name\":\"notes-test-db\"},{\"Name\":\"notes-test-db-$wanted\"}]"
  upgrade > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  grep -q "notes-test-db-$wanted is left from an upgrade" "$REPORT" && not_called 'postgres create|step=|apps destroy'
}
t_upgrade_undoes_everything_when_the_rows_differ() {
  upgrade_env; on docker '*step=count*--port 15435*' 'public.flyway_schema_history 2
public.note 2'
  upgrade > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  called 'step=reset .*--port 15434' && called "apps destroy notes-test-db-$wanted --yes" \
    && not_called 'secrets import|machine stop' && called 'flyctl agent stop' \
    && grep -q 'failed before the switch; notes-test-db is in use and writable' "$REPORT"
}
t_upgrade_undoes_everything_when_the_restore_fails() {
  upgrade_env; on docker '*pg_restore*' FAIL
  upgrade > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  called 'step=reset' && called "apps destroy notes-test-db-$wanted --yes" && not_called 'step=count|secrets import'
}
t_upgrade_switches_back_when_the_app_does_not_become_healthy() {
  upgrade_env; on docker '*step=count*--port 15435*' 'public.flyway_schema_history 2
public.note 3'
  on curl '*actuator/health*' FAIL
  upgrade > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  [ "$(grep -c 'secrets import' "$CALLS")" -eq 2 ] && called 'step=back .*--port 15434' \
    && called "machine stop m2 --app notes-test-db-$wanted" && not_called 'machine stop m1|apps destroy|snapshots create' || return 1
  grep -qE "$(url_of notes-test-db)\.flycast:5432/notes_test" <<< "$(tail -1 "$CALLS.stdin")" \
    || { echo "  not switched back: $(cat "$CALLS.stdin")"; return 1; }
  grep -q "did not become healthy on notes-test-db-$wanted" "$REPORT" && ! grep -q 'failed before the switch' "$REPORT"
}

t_reconcile_upgrades_an_older_postgres_and_goes_on_with_the_new_cluster() {
  export PROXY_TRIES=0 HEALTH_DELAY=0
  on flyctl 'ssh console --app notes-test-db *postgres --version*' 'postgres (PostgreSQL) 17.2 (Ubuntu)'
  on flyctl 'ssh console*OPERATOR_PASSWORD*' operatorsecret
  on flyctl "machines list --app notes-test-db-$wanted --json" '[{"id":"m2","state":"started","config":{"guest":{"memory_mb":'"$((memory + 256))"'}}}]'
  on flyctl "volumes list --app notes-test-db-$wanted*" '[{"id":"vol2"}]'
  on docker '*step=count*' 'public.note 3'
  healthy
  "$root/infra/reconcile.sh" > /dev/null 2>&1 || { cat "$REPORT"; return 1; }
  grep -q 'upgraded the Postgres' "$REPORT" && called "machine update m2 --app notes-test-db-$wanted --vm-memory $memory" \
    && called "volumes update vol2 --app notes-test-db-$wanted --scheduled-snapshots --snapshot-retention 30" \
    && not_called 'postgres attach' || { echo "  report: $(cat "$REPORT")"; return 1; }
}
t_reconcile_goes_on_with_the_old_cluster_when_the_upgrade_fails() {
  export PROXY_TRIES=0
  on flyctl 'ssh console --app notes-test-db *postgres --version*' 'postgres (PostgreSQL) 17.2 (Ubuntu)'
  on docker 'manifest inspect*' FAIL
  healthy
  "$root/infra/reconcile.sh" > /dev/null 2>&1 || { cat "$REPORT"; return 1; }
  grep -q 'does not exist yet' "$REPORT" && not_called 'postgres create' && [ "$(wc -l < "$REPORT")" -eq 1 ] \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}
t_reconcile_reports_two_started_clusters_and_leaves_the_database_alone() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"},{"Name":"notes-test-db-99"}]'
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  grep -q 'more than one Postgres cluster of notes-test is started (notes-test-db notes-test-db-99)' "$REPORT" \
    && not_called "$writes|apps destroy|postgres-flex" || { echo "  report: $(cat "$REPORT")"; return 1; }
}
t_reconcile_removes_an_old_cluster_30_days_after_it_stopped() {
  on flyctl 'apps list*' '[{"Name":"notes-test"},{"Name":"notes-test-db"},{"Name":"notes-test-db-98"},{"Name":"notes-test-db-99"}]'
  on flyctl 'machines list --app notes-test-db --json' '[{"id":"o","state":"stopped","updated_at":"2026-01-01T00:00:00.5Z"}]'
  on flyctl 'machines list --app notes-test-db-98 --json' "[{\"id\":\"y\",\"state\":\"stopped\",\"updated_at\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}]"
  on flyctl 'machines list --app notes-test-db-99 --json' '[{"id":"n","state":"started","config":{"guest":{"memory_mb":'"$memory"'}}}]'
  on flyctl 'ssh console --app notes-test-db-99 *postgres --version*' "postgres (PostgreSQL) $wanted.1"
  healthy
  "$root/infra/reconcile.sh" > /dev/null || return 1
  called 'apps destroy notes-test-db --yes' && not_called 'apps destroy notes-test-db-9' \
    && grep -q 'destroyed the old Postgres cluster notes-test-db, stopped since 2026-01-01' "$REPORT" && [ "$(wc -l < "$REPORT")" -eq 1 ] \
    || { echo "  report: $(cat "$REPORT")"; return 1; }
}

# The check of the GitHub App (github-app.sh) against a fake curl, with a key made for the test.
app_env() {
  export APP_ID=123 GH_REPO=o/r MANIFEST=$T/app.json
  APP_KEY=$(openssl genrsa 2048 2> /dev/null); export APP_KEY
  printf '%s' '{"name":"a","default_permissions":{"issues":"write","metadata":"read"},"default_events":[]}' > "$MANIFEST"
  on curl '*/apps/a' FAIL
  on curl '*/app' '{"slug":"a","owner":{"login":"o"},"permissions":{"metadata":"read","issues":"write"},"events":[]}'
  on curl '*/app/installations' '[{"id":7,"account":{"login":"o"},"repository_selection":"selected","permissions":{"issues":"write","metadata":"read"}}]'
  on curl '*/app/installations/7/access_tokens' '{"token":"insttoken"}'
  on curl '*/installation/repositories*' '{"repositories":[{"full_name":"o/r"}]}'
}
app_check() { "$root/infra/github-app.sh"; }
t_github_app_reports_nothing_when_the_app_is_as_the_manifest_says() {
  app_env
  out=$(app_check) || return 1
  [ -z "$out" ] || { echo "  report: $out"; return 1; }
  called 'curl .*-X DELETE .*Bearer insttoken.*/installation/token' || return 1
  # A JWT signed with the key: header.payload.signature, the payload names the App.
  jwt=$(grep -m1 -oE 'Bearer [A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+' "$CALLS" | cut -d' ' -f2)
  payload=$(cut -d. -f2 <<< "$jwt" | tr '_-' '/+'); while [ $((${#payload} % 4)) -ne 0 ]; do payload+="="; done
  [ "$(base64 -d <<< "$payload" | jq -r .iss)" = 123 ] || { echo "  no JWT of the App: $jwt"; return 1; }
  ! grep -q 'BEGIN' "$CALLS" || { echo "  the key is in a command line"; return 1; }
}
t_github_app_reports_other_permissions_of_the_app_and_of_its_installation() {
  app_env; : > "$RESPONSES"; on curl '*/apps/a' FAIL
  on curl '*/app' '{"slug":"a","owner":{"login":"o"},"permissions":{"metadata":"read","issues":"write","administration":"write"},"events":["push"]}'
  on curl '*/app/installations' '[{"id":7,"account":{"login":"o"},"repository_selection":"all","permissions":{"issues":"read","metadata":"read"}}]'
  on curl '*/app/installations/7/access_tokens' '{"token":"insttoken"}'
  on curl '*/installation/repositories*' '{"repositories":[{"full_name":"o/r"},{"full_name":"o/other"}]}'
  out=$(app_check) || return 1
  grep -q 'its permissions are .*administration' <<< "$out" && grep -q 'its events are \["push"\]' <<< "$out" \
    && grep -q 'installation is for all repositories' <<< "$out" && grep -q 'installation has the permissions .*"issues":"read"' <<< "$out" \
    && grep -q 'its token sees \["o/other","o/r"\], not only o/r' <<< "$out" && [ "$(wc -l <<< "$out")" -eq 5 ] \
    || { echo "  report: $out"; return 1; }
}
t_github_app_reports_a_missing_installation() {
  app_env; : > "$RESPONSES"; on curl '*/apps/a' FAIL
  on curl '*/app' '{"slug":"a","owner":{"login":"o"},"permissions":{"metadata":"read","issues":"write"},"events":[]}'
  on curl '*/app/installations' '[]'
  out=$(app_check) || return 1
  grep -q 'it is installed 0 times' <<< "$out" && not_called 'access_tokens'
}
t_github_app_fails_when_it_cannot_be_asked() {
  app_env; : > "$RESPONSES"; on curl '*/apps/a' FAIL; on curl '*/app' FAIL
  app_check > /dev/null 2>&1 && { echo "  exited 0"; return 1; }
  not_called 'installations'
}
t_github_app_reports_an_app_that_is_not_set_up() {
  app_env
  out=$(APP_KEY='' app_check) || return 1
  grep -q '^- the GitHub App a: it is not set up' <<< "$out" && not_called 'curl' || { echo "  report: $out"; return 1; }
}
t_github_app_reports_a_public_app() {
  app_env; : > "$RESPONSES"; on curl '*/apps/a' '{"slug":"a"}'; on curl '*/app' FAIL
  grep -q 'it is public' <<< "$(app_check 2> /dev/null)"
}
t_github_app_prints_the_link_with_the_settings_of_the_manifest() {
  out=$(APP_ID='' APP_KEY='' GH_REPO=o/r MANIFEST=$root/.github/apps/reviewer.json "$root/infra/github-app.sh" link) || return 1
  [[ $out == 'https://github.com/organizations/o/settings/apps/new?name=fourteen-harness-reviewer&description=Publishes%20'* ]] \
    && [[ $out == *'&public=false&webhook_active=false&'* && $out == *'&checks=write'* && $out == *'&pull_requests=write'* && $out == *'&contents=read'* ]] \
    && [ "$(wc -l <<< "$out")" -eq 1 ] && not_called 'curl' || { echo "  link: $out"; return 1; }
}
t_github_app_the_manifests_of_the_repository_are_valid() {
  for manifest in "$root"/.github/apps/*.json; do
    jq -e '(.name | length > 0 and length <= 34) and (.default_permissions | type == "object") and (.default_events | type == "array") and .public == false and .hook_attributes.active == false' \
      "$manifest" > /dev/null || { echo "  $manifest is not a valid manifest"; return 1; }
  done
}
# Who judges a change must not be able to write it.
t_github_app_the_reviewer_writes_only_checks_and_pull_requests() {
  [ "$(jq -c '[.default_permissions | to_entries[] | select(.value != "read") | .key] | sort' "$root/.github/apps/reviewer.json")" = '["checks","pull_requests"]' ]
}

# The date of the OAuth token of the agents (agent-token.sh).
token_check() { HAS_TOKEN=$1 EXPIRES=$2 TODAY=2027-01-01 "$root/infra/agent-token.sh"; }
t_agent_token_reports_nothing_when_there_is_time_or_no_token() {
  out=$(token_check true 2027-02-01 && token_check false '') || return 1
  [ -z "$out" ] || { echo "  report: $out"; return 1; }
}
t_agent_token_warns_from_30_days_before() {
  grep -q '^- .* expires in 30 days, on 2027-01-31' <<< "$(token_check true 2027-01-31)" \
    && grep -q '^- .* expired on 2027-01-01' <<< "$(token_check true 2027-01-01)"
}
t_agent_token_reports_a_missing_date_and_one_that_is_none() {
  grep -q '^- .* is not set' <<< "$(token_check true '')" \
    && grep -q '^- .* is no date' <<< "$(token_check true 2027-02-31)" \
    && grep -q '^- .* is no date' <<< "$(token_check true tomorrow)"
}

for t in $(declare -F | awk '{print $3}' | grep '^t_'); do
  setup
  if out=$( ( "$t" ) 2>&1 ); then echo "ok    $t"; else echo "FAIL  $t"; [ -z "$out" ] || sed 's/^/      /' <<< "$out"; failed=$((failed + 1)); fi
  rm -rf "$T"
done
[ "$failed" -eq 0 ] || { echo "$failed failed"; exit 1; }

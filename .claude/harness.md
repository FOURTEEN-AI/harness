# Rules of the harness

These rules belong to the harness and are the same in every project that has it. Project-specific notes
are in `CLAUDE.md`.

## Harness integrity

A change of a file of the gates (CI workflows, hooks, policies, build and lint configuration,
thresholds, baselines; `.github/harness-integrity.sh --list` prints them), and a suppression that is
added in the code (`@SuppressWarnings`, `eslint-disable`, ...), needs `Harness-Change: <reason>` in a
commit message. Never write a declaration to get green: change a gate only when the task needs it, and
name the real reason. The skills `eventstorming-model` (model, domain, application) and `new-check`
(a new check) have the details.

A change of the database schema that can break the running version, or lose data, needs
`Schema-Change: <reason>`: an applied migration that is edited, deleted or renamed (a fix is a new
migration), a line removed or changed in the schema snapshot `src/test/resources/schema/schema.txt`, or
a risky statement that a new migration accepts with `-- schema-diff: <reason>`. Other added migrations
and added lines need none.

## Decisions

`docs/adr` holds the decisions that no gate can check in full; `.github/adr-review.sh review` checks the
commits of the branch against them, and the check `adr-review` does so for a pull request. Fix a finding.
`ADR-Exception: <number> <reason>` in a commit message lets it pass, but only a human decides that: never
write the line on your own.

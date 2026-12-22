# Architecture decision records

Decisions of the harness that no deterministic gate can check in full. They hold in every project
with this harness. A decision that a gate enforces has no record here: its reason stands next to the
gate.

| ADR | Decision | Status |
|-----|----------|--------|
| [0001](0001-business-rules-in-the-decider.md) | Business rules live in the decider | Accepted |
| [0002](0002-read-models-from-state.md) | Read models are rebuilt from state, not from events | Accepted |
| [0003](0003-idempotent-event-handlers.md) | Policies and read models are idempotent | Accepted |
| [0004](0004-exceptions-carry-the-real-reason.md) | An exception to a gate carries its real reason | Accepted |
| [0005](0005-trust-boundary-of-agents.md) | An agent holds no write access and trusts no foreign text | Accepted |

## Rules for a record

- **Admission:** only a decision that needs judgement. When a gate can check it, write the gate.
- **Head:** which changes the record applies to, read by `.github/adr-review.sh`. One match is enough:
  `paths` (without those of `except`) for the changed files, `commits` for the lines of the commit
  messages. Each is an extended regular expression on one line, in single quotes.
- **Violations** and **Allowed:** examples from both sides of the line, so that two reviewers come to
  the same result.
- **Gates:** what is checked already, so that a review does not repeat it.
- **Change:** an accepted record is not rewritten. A new record replaces it, and the old one gets the
  status "Superseded by" with a link. When a gate takes over a decision, its record is superseded by
  that gate.

## Checking a change

`.github/adr-review.sh review` checks the commits of the current branch against the records that apply,
with one Claude call per record. For a pull request, `adr-review.yml` does the same after a green CI, with
the script, the prompt and the records of `main`, and sets the check `adr-review`:

| Check | When |
|-------|------|
| green | no record applies, or nothing breaks one |
| red | a decision is broken; the pull request gets a comment with each finding |
| neutral ("not checked") | the review failed (limit, network), or the change comes from a fork. It does not block |

**Exception:** when a human decides that a record does not hold for a change, a line
`ADR-Exception: 0003 <reason>` in a commit message lets the findings of this record pass. They are still
shown. In a pull request of the agents (`fourteen-harness-author`) the line has no effect.

After a change of a record or
of the prompt, `.github/adr-review/eval.sh` measures the judgement on changes with a known answer.

# Architecture decision records

Decisions of the harness that no deterministic gate can check in full. They hold in every project
with this harness. A decision that a gate enforces has no record here: its reason stands next to the
gate.

| ADR | Decision | Status |
|-----|----------|--------|
| [0001](0001-business-rules-in-the-decider.md) | Business rules live in the decider | Proposed |
| [0002](0002-read-models-from-state.md) | Read models are rebuilt from state, not from events | Proposed |
| [0003](0003-idempotent-event-handlers.md) | Policies and read models are idempotent | Proposed |
| [0004](0004-exceptions-carry-the-real-reason.md) | An exception to a gate carries its real reason | Proposed |
| [0005](0005-trust-boundary-of-agents.md) | An agent holds no write access and trusts no foreign text | Proposed |

## Rules for a record

- **Admission:** only a decision that needs judgement. When a gate can check it, write the gate.
- **Applies to:** the paths whose change can break the decision.
- **Violations** and **Allowed:** examples from both sides of the line, so that two reviewers come to
  the same result.
- **Gates:** what is checked already, so that a review does not repeat it.
- **Change:** an accepted record is not rewritten. A new record replaces it, and the old one gets the
  status "Superseded by" with a link. When a gate takes over a decision, its record is superseded by
  that gate.

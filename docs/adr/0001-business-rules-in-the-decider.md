---
paths: '^(src/main/java/.+\.java|frontend/src/.+\.tsx?)$'
except: '(\.test\.tsx?|api\.d\.ts|test-helpers\.ts)$'
---

# 0001: Business rules live in the decider

- **Status:** Proposed
- **Date:** 2026-12-22

## Context

A command is decided by one decider in the domain, an aggregate or a domain service. A business rule
that stands elsewhere works and can be tested, so no gate finds it. But the model does not show it,
another way into the use case can miss it, and two copies of it drift apart.

## Decision

Every business rule is decided in the domain: by the decider, or by a value object when the rule
concerns the value alone. A use case loads what the decision needs, calls the decider, stores the
result and sends the events. It may branch to control that flow, not to decide.

The test for a condition: **would it change when a business rule changes?** Then it belongs in the
domain.

## Violations

- A use case counts the reminders of a note and refuses the sixth. Right: it loads the number and
  passes it to the decider, which knows the limit.
- A use case or a policy decides whether a command takes effect, from the status of an aggregate or
  the current time.
- A `where` clause of a write, or a filter in a lambda, leaves out rows because of a business rule
  that the domain does not know.
- A controller refuses an input for a business reason that the domain would accept.
- Only the frontend enforces a rule.

## Allowed

- The use case reports that an aggregate does not exist, sends an event only when the decider returns
  one, or loops over the results of the decider.
- Handling of a technical failure, such as a retry.
- A controller checks the form of the request: a required field is there, a date can be parsed.
- The frontend repeats a rule of the domain to help the user early; the domain still enforces it.
- A query selects and sorts what a screen shows.

## Gates

`EventStormingGateTest` proves that the use case calls the decider and sends the events it returns.
`OnionArchitectureTest` checks the direction of the dependencies. PIT proves that the logic of domain
and application is tested. None of them sees whether a condition is a business rule.

## Consequences

The domain tests cover every business rule without Spring or a database. A decider sometimes takes
values that the use case has to load first.

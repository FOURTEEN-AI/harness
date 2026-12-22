---
paths: '^(src/main/java/.+/(application|infrastructure|domain)/.+\.java|src/test/java/.+/invariants/.+\.java|eventstorming/[^/]+\.yaml)$'
---

# 0003: Policies and read models are idempotent

- **Status:** Accepted
- **Date:** 2026-12-22

## Context

The outbox delivers an event at least once: after a crash or a failed handler it comes again. The order
of two events is not guaranteed either. An event has no id of its own that a handler could remember.

## Decision

Handling an event twice leaves the same state as handling it once and sends no further event. A read
model also ends in the right state when events arrive in another order. Idempotence rests on the
identity of the aggregate in the event, and on state that shows whether the work is done.

Each policy and each read model has an invariant that says so. Its test delivers the **same** event
twice to the real handler and checks the **state and the events** after the second delivery.

## Violations

- A handler adds to a counter (`set total = total + 1`) without checking whether the event was counted.
- An insert without a key that rejects or ignores the second one.
- A policy has an effect outside the database, such as a mail, that a second delivery repeats.
- A late "created" event brings back the row of an aggregate that was removed.
- The test has the right name but delivers once, delivers two different events, or checks only that no
  exception is thrown.

## Allowed

- `insert ... on conflict do nothing`, a delete by id, or setting a value that does not depend on the
  previous one.
- A projection that reads the aggregate itself, so that a late event finds nothing to insert.
- A decider that returns no event when nothing changes.

## Gates

`EventStormingGateTest` checks that the invariant has a test class and a `@Nested` class with its name,
not what the test does. PIT covers the policies, but not the read models in the infrastructure.

## Consequences

Redelivery is safe, so the outbox may retry without limit. An effect outside the database needs a
record of its own that says whether it has happened.

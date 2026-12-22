---
paths: '^(src/main/java/.+/infrastructure/.+\.java|src/main/resources/.+/migration/.+\.sql|src/main/resources/application\.yml|eventstorming/[^/]+\.yaml)$'
---

# 0002: Read models are rebuilt from state, not from events

- **Status:** Proposed
- **Date:** 2026-12-22

## Context

The outbox is transient: a delivered event is deleted (`completion-mode: delete`). So there is no
history to replay. A read model that needs one cannot be repaired after a bug or a lost delivery.

## Decision

The state of the aggregates that exist is the only source of truth. `rebuild()` of a read model
derives its complete content from that state alone and gives what the projection of the events gives.

## Violations

- `rebuild()` reads the table of the outbox, or keeps old rows of the read model because they cannot
  be derived.
- A read model holds something that only an event knew, such as the number of deleted notes or the
  time of a deletion.
- `rebuild()` covers only some of the columns or rows that the event handlers write.
- A change keeps completed events to replay them.

## Allowed

- An event handler writes a value from the event when the same value is in the state of the aggregate.
- History that the business needs, modelled as an aggregate of its own. A read model can then be
  rebuilt from it.

## Gates

`EventStormingGateTest` checks that a read model has a method `rebuild()`. The test of the invariant
"neuaufbau gleich projektion" compares both ways, but only for the data that it creates. Nothing checks
where `rebuild()` reads from.

## Consequences

A read model can be dropped and rebuilt at any time. A question about the past needs an aggregate
that records it from the start.

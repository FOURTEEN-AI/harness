# EventStorming as a checkable domain model

`eventstorming/<context>.yaml` is the specification of a bounded context. The code must say the
same; the gate (`EventStormingGateTest`, one run per context) fails the build on every difference, in both directions. Read this
file before you change the model or the code of a context.

- Models: [Notizen.yaml](Notizen.yaml) and [Erinnerungen.yaml](Erinnerungen.yaml), validated by
  [schema.json](schema.json).
- Boards (generated, for review): [Notizen](../docs/eventstorming/Notizen.md),
  [Erinnerungen](../docs/eventstorming/Erinnerungen.md).
- Structure of the code (generated): [Notizen](../docs/domain-model/Notizen.md),
  [Erinnerungen](../docs/domain-model/Erinnerungen.md).
- Gate and its tests: `src/test/java/de/fourteen/eventstorming/`.

## The loop

1. Change the model (`<Context>.yaml`) and the code together.
2. `./gradlew test --tests '*EventStormingGate*'` (seconds, no Docker). Every finding names the check, the
   element of the model, the element of the code and the direction (`model → code` or
   `code → model`). Fix what the finding says; do not weaken the gate.
3. Regenerate the views: the pre-commit hook does it, by hand
   `UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'` and
   `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`.
4. Before a pull request: `./gradlew build` and `./gradlew eventEvolutionCheck`.

The gate checks consistency, not whether the model is right in business terms, and not what an
invariant says: it asks that the test class exists and that it has a `@Nested` class for every
invariant, named like the id with underscores ("text ist nie leer" is `text_ist_nie_leer`). The test
class describes the element of the domain, each nested class one invariant of it; the id is the
wording of the model, literally. See `Erstellungsprotokoll_Test`.

## Names

A space becomes an underscore: "Notiz erstellt" is `Notiz_erstellt`, "Antrag prüfen" is `Antrag_prüfen`.
A command is a method; its name follows the same rule: "Notiz entfernen" is `Notiz_entfernen`.
Umlauts are allowed. Names are unique across all element types of a context. The annotation gives
the role, the name the identity. Payload fields are named as in the model. The type of a field of a
command is a class with `@ValueObject` in the domain. The type of a field of an event is `String`,
a primitive type (`long`, `int`, ...), `Instant` or a type of the ring `events` (check
`Business type`): an event is the published language of the context and holds no type of the
domain.

## Elements and where they live

| Model | Code | Proof of the edge |
|-------|------|-------------------|
| decider, `kind: aggregate` | domain: `@AggregateRoot`, one `@CommandHandler` method named like the command; it returns its events | `handledBy` = the class of that method |
| decider, `kind: service` | domain: jMolecules `@Service`, `@CommandHandler` method named like the command; returns its events; gets aggregates only from repository ports | same |
| command | application: one public `@CommandHandler` method (the use case) in a class of its own; its parameters are the payload | the use case calls the handler of `handledBy` and sends the events it returns; there is no type for a command |
| event | events: record with `@DomainEvent`, never in the domain (check `Events`); the port `DomainEvents` (application, `@SecondaryPort`) has one `publish(Event)` for it | the handler returns the event, the use case calls that overload; that is `emits` |
| policy | application: class with a method `@DomainEventHandler` and `@ApplicationModuleListener` that takes the event | the parameter is `on`; calls to a use case are `issues` |
| read model | infrastructure: `@QueryModel`, handler methods as the policy, a method `rebuild()` | the parameters are `from` |
| invariant | a test class with the name from `test`, and in it a `@Nested` class named like the id | both classes exist |

| actor, ui of a command | web: a method of a `@RestController` calls the use case; frontend: `data-ui="<ui>"` and the type `paths['/api/…']['post']` | check `Entry points` |
| usedBy, ui of a read model | web: a GET method calls an application service that depends on a port of the domain that the read model implements; frontend as above | check `Entry points` |

One decider handles exactly one command: give two commands two deciders. A decider never sends an
event: its handler returns the events it decides on, and the use case of the command sends them. A
handler returns the event (`Notiz_entfernt`), an `Optional` of it when there may be none, a `List`
of it when there may be several, or, for a new aggregate, a record nested in the aggregate that
holds the aggregate and the event (`Notiz.Entscheidung`). Never a supertype: the port has one
`publish` per event and none for `Event` or `Object`. An event is only ever sent through the port
`DomainEvents`, which belongs to the application ring; `ApplicationEventPublisher` appears only in
its adapter. Only an application service, the adapter and the wiring depend on the port. The
handler of a command is called by the use case of that command and nowhere else. The use case and
the handler of the decider have the name of the command; the handler takes the parameters of the
use case first, in the same order, and then only what it needs (the identity). Parameter names are
the fields of the payload, so the build compiles with `-parameters`. A new aggregate gets its
identity from the repository (`nextId()`) as a parameter of the handler after the payload.

The id of an invariant is written in words with spaces, in lower case, without hyphens
("text is never blank").

Delivery is at least once. Every policy and every read model is idempotent, and has an invariant and
a test that says so.

## Outbox and event metadata

An event is written to the outbox (the Event Publication Registry of Spring Modulith) in the
transaction of the state; a rollback discards it, delivery follows the commit and is retried until it
completes. A policy runs in a transaction of its own, and its command is a new pass through the use
case of that command.

An event has no envelope with an id or a time of its own: a generic `EventEnvelope<E>` loses the type
of `E` when the outbox retries it (Jackson 3 refuses polymorphic typing for `Object`). Idempotence
rests on the identity in the event (`notizId`), not on an event id.

The outbox is transient (`spring.modulith.events.completion-mode: delete`). A read model is rebuilt
from the state of the aggregates that still exist, never from the history of events; a read model that
depends on deleted aggregates or on history cannot be rebuilt.

## Limits of the gate

The gate proves that an edge can happen, not that it happens when it should:

- A model that is consistent but wrong in business terms passes.
- A handler that returns an event shows that the event can be sent, not under which condition; only
  the test of the invariant covers that. A use case that drops a returned event is found, one that
  sends it under the wrong condition is not.
- A test class and its `@Nested` class must exist; what they test is not checked. That holds for
  idempotence too.
- Projection and `rebuild()` can drift apart; only the invariant that compares them catches it.
- The gate reads the return type of a handler down to a depth of 3, and a record counts only when it
  is nested in the decider itself.
- A call in a lambda counts for the enclosing class. Where it stands, and whether it is reached, is not
  checked.

## Actor, UI and read access

`ui` and `usedBy` are proven, `actor` is not: the code has no roles, so `actor` stays documentation, and
the gate asks only that a command with an actor has a `ui`.

- A command with `actor` or `ui` has an endpoint. A command with neither has none: no controller
  calls its use case (policies call it).
- A read model with `usedBy` has a `ui` and a GET endpoint. The read model lives in the
  infrastructure and `web` does not reach into it, so the read goes through a port of the domain
  that the read model implements (`GeplanteErinnerungenSicht`) and an application service that
  depends on the port (`GeplanteErinnerungenAuflisten`). A read model nobody uses has no `usedBy`.
- The frontend (`frontend/src`) marks the UI with `data-ui="<ui>"` and uses each endpoint as a
  type of the generated description of the API, `paths['/api/notes']['post']`. The compiler checks
  that the endpoint exists, the gate checks that the frontend names it.

## Events change only additively

A new field is `optional: true` in the model and `@Nullable` in the code. Nothing is removed,
renamed or changed in type. A break needs a migration of the outbox as a new file under
`src/main/resources/outbox-migrations/` in the same pull request; `./gradlew eventEvolutionCheck`
compares with `origin/main`.

## A new context

A context is named once, and the rest follows from the name; the gate checks both:

- The file is `eventstorming/<Context>.yaml`: `Notizen.yaml` for the context Notizen (check `File`).
- The code is in the package `de.fourteen.notes.<context in lower case>`: `de.fourteen.notes.notizen`, with the
  rings `events`, `domain`, `application` and `infrastructure` below it (check `Package`). Gate and tests of
  the gate are no context and live in `de.fourteen.eventstorming`.

A model without code is a draft: it lives in `eventstorming/entwurf/` until the code exists. The
gate, the board and the structure of the code read only the `.yaml` files directly in
`eventstorming/`, and each of them needs the package of its context. A draft is not checked, not even
against the schema. When the code exists and the gate is green, the file moves to `eventstorming/`
in the same commit as the code.

`EventStormingGateTest` runs for every package below `de.fourteen.notes` and needs no change for a new
context: the model is `eventstorming/<Context>.yaml`, the neighbors are the contexts named in
`imports`. A package without a model, or a model without a package, fails the build. The architecture checks in `de.fourteen.architecture` (onion rings,
jMolecules, mutability, domain types) need nothing: they run for every package below `de.fourteen.notes`.

The gate takes the model file and the base package as parameters
(`Gate.check(model, base, mainClasses, testClasses)`). The fixtures live below `de.fourteen.fixture`,
so they do not look like contexts of the product; for them the root of the check `Package` is a
parameter (`Gate.check(model, root, base, mainClasses, testClasses, neighbors)`). The context of the tests,
`src/test/resources/contexts/Leistungsantrag.yaml` with the code in
`src/test/java/de/fourteen/fixture/leistungsantrag`, shows a second one, and `EventStormingGateNegativeTest` breaks it
in every way the gate must find.

## Events of another context

A policy or a read model that listens to an event of another context lists it under `imports`
and names it in `on` or `from` like an event of its own. A command cannot emit it.

```yaml
imports:
  - context: Notizen
    event: Notiz entfernt
    payload:
      - { name: id, type: NotizId }
```

The event is imported, not copied. The handler takes the record of the other context
(`de.fourteen.notes.notizen.events.Notiz_entfernt`); the context has no record of that name of its own.
The payload of an event is made of primitive types, `String` and `Instant`, so a listener
needs no class of the domain of the other context. A command of this context that carries the same
identity has a value object of its own (`NotizId` in `de.fourteen.notes.erinnerungen.domain`).

The gate gets the neighbors as a list: `Gate.check(model, base, main, tests, neighbors)`, where
`Neighbor(modelFile, base, main)` is the model file, the base package and the classes of the other
context. It does not check the neighbor itself; the gate of that context does. It checks, in the
check `Imports`:

- the neighbor is given and its model has the event with the same payload (name, type, `optional`),
- its code has the record with `@DomainEvent` in its ring `events`,
- a policy or read model of this context uses the import, and its handler takes exactly that
  record,
- this context has no copy of the event.

The ring `events` is what other contexts see, and the only thing they see: a context knows the
events of another context and nothing else of it (`ContextBoundaryTest`, on every name of the form
`de.fourteen.notes.<other context>.<ring>` in the sources). The ring knows no other ring of its own
context, so an event never holds a type of the domain (check `Events`, `OnionArchitectureTest`);
the domain uses the events, as the deciders return them.
Spring Modulith checks the same boundary on the compiled classes (`ModulithTest`): every context is
a module, the package `events` is its named interface (`@NamedInterface("events")` in the
`package-info.java`), everything else is internal, and the modules have no cycle.

`src/test/resources/contexts/Auszahlung.yaml` with the code in
`src/test/java/de/fourteen/fixture/auszahlung` listens to `Antrag geprüft` of the example
Leistungsantrag, which has nothing to do with the product; `EventStormingGateImportTest` breaks it in
each of these ways.

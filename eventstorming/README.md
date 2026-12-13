# EventStorming as a checkable domain model

`eventstorming/<context>.yaml` is the specification of a bounded context. The code must say the
same; `EventStormingGateTest` fails the build on every difference, in both directions. Read this
file before you change the model or the code of a context.

- Model: [notes.yaml](notes.yaml), validated by [schema.json](schema.json).
- Board (generated, for review): [docs/eventstorming/notes.md](../docs/eventstorming/notes.md).
- Structure of the code (generated): [docs/domain-model.md](../docs/domain-model.md).
- Gate and its tests: `src/test/java/de/fourteen/notes/eventstorming/`.

## The loop

1. Change the model (`notes.yaml`) and the code together.
2. `./gradlew test --tests '*EventStormingGate*'` (seconds, no Docker). Every finding names the check, the
   element of the model, the element of the code and the direction (`model → code` or
   `code → model`). Fix what the finding says; do not weaken the gate.
3. Regenerate the views: the pre-commit hook does it, by hand
   `UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'` and
   `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`.
4. Before a pull request: `./gradlew build` and `./gradlew eventEvolutionCheck`.

The gate checks consistency, not whether the model is right in business terms, and not what an
invariant says: it asks only that the test class exists.

## Names

A space becomes an underscore: "Note created" is `Note_created`, "Antrag prüfen" is `Antrag_prüfen`.
Umlauts are allowed. Names are unique across all element types of a context. The annotation gives
the role, the name the identity. Payload fields are named as in the model; the type of a field is a
class with `@ValueObject` in the domain.

## Elements and where they live

| Model | Code | Proof of the edge |
|-------|------|-------------------|
| decider, `kind: aggregate` | domain: `@AggregateRoot`, one `@CommandHandler` method; the command is its first parameter | `handledBy` = the type of that parameter |
| decider, `kind: service` | domain: jMolecules `@Service`, `@CommandHandler` method; gets aggregates only from repository ports | same |
| command | domain: record with `@Command` | one application service with `execute(Command)` that calls the handler of `handledBy` |
| event | domain: record with `@DomainEvent`; the port `DomainEvents` has one `publish(Event)` for it | the decider calls that overload; that is `emits` |
| policy | application: class with a method `@DomainEventHandler` and `@ApplicationModuleListener` that takes the event | the parameter is `on`; calls to `execute` are `issues` |
| read model | infrastructure: `@QueryModel`, handler methods as the policy, a method `rebuild()` | the parameters are `from` |
| invariant | a test class with the name from `test` | the class exists |

One decider handles exactly one command: give two commands two deciders. An event is only ever sent
through the port `DomainEvents`; `ApplicationEventPublisher` appears only in its adapter. The handler
of a command is called by the application service of that command and nowhere else. A new
aggregate gets its identity from the repository (`nextId()`) as a parameter of the handler after the
command.

Delivery is at least once. Every policy and every read model is idempotent, and has an invariant and
a test that says so.

## Events change only additively

A new field is `optional: true` in the model and `@Nullable` in the code. Nothing is removed,
renamed or changed in type. A break needs a migration of the outbox as a new file under
`src/main/resources/outbox-migrations/` in the same pull request; `./gradlew eventEvolutionCheck`
compares with `origin/main`.

## A new context

The gate takes the model file and the base package as parameters
(`Gate.check(model, base, mainClasses, testClasses)`). The context of the tests,
`src/test/resources/eventstorming/leistungsantrag.yaml` with the code in
`src/test/java/de/fourteen/antrag`, shows a second one, and `EventStormingGateNegativeTest` breaks it
in every way the gate must find.

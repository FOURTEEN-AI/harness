# Domain model

Generated from the classes of `de.fourteen.notes.domain` by `DomainModelTest`; do not edit.
The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
then commit this file. `./gradlew build` fails while it differs.

A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
signature of an operation. The building block is the `<<stereotype>>`.

```mermaid
classDiagram
    class Note {
        <<AggregateRoot>>
        NoteId id
        NoteText text
        OffsetDateTime createdAt
    }
    class NoteId {
        <<ValueObject>>
        long value
    }
    class NoteRepository {
        <<Repository>>
        +add(NoteText) Note
        +newestFirst() List~Note~
        +remove(NoteId) boolean
    }
    class NoteService {
        <<UseCases>>
        +create(String) Note
        +delete(long) void
        +list() List~Note~
    }
    class NoteText {
        <<ValueObject>>
        String value
        +of(String)$ NoteText
    }
    Note *-- NoteId
    Note *-- NoteText
    NoteRepository ..> Note
    NoteRepository ..> NoteId
    NoteRepository ..> NoteText
    NoteService --> NoteRepository
    NoteService ..> Note
```

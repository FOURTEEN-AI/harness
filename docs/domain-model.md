# Domain model

Generated from the classes of `de.fourteen.notes.domain` by `DomainModelTest`; do not edit.
The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
then commit this file. `./gradlew build` fails while it differs.

A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
signature of an operation. The building block is the `<<stereotype>>`.

```mermaid
classDiagram
    class Activity {
        <<AggregateRoot>>
        ActivityId id
        CountedNotes counted
        +handle(Record_activity, DomainEvents) Activity
    }
    class ActivityId {
        <<ValueObject>>
        long value
        +single()$ ActivityId
    }
    class ActivityRepository {
        <<Repository>>
        +current() Activity
        +save(Activity) void
    }
    class Activity_recorded {
        <<DomainEvent>>
        Occurrences total
    }
    class CountedNotes {
        <<ValueObject>>
        Set~NoteId~ notes
        +contains(NoteId) boolean
        +total() Occurrences
        +with(NoteId) CountedNotes
    }
    class CreateNote {
        <<UseCases>>
        +execute(Create_note) Note
    }
    class Create_note {
        <<Command>>
        NoteText text
    }
    class DeleteNote {
        <<UseCases>>
        +execute(Delete_note) void
    }
    class Delete_note {
        <<Command>>
        NoteId id
    }
    class DomainEvents {
        <<Port>>
        +publish(Note_created) void
        +publish(Note_deleted) void
        +publish(Activity_recorded) void
    }
    class ListNotes {
        <<UseCases>>
        +all() List~Note~
    }
    class Note {
        <<AggregateRoot>>
        NoteId id
        NoteText text
        OffsetDateTime createdAt
        +handle(Create_note, NoteId, DomainEvents)$ Note
    }
    class NoteId {
        <<ValueObject>>
        long value
    }
    class NoteRepository {
        <<Repository>>
        +add(Note) void
        +newestFirst() List~Note~
        +nextId() NoteId
        +remove(NoteId) boolean
    }
    class NoteText {
        <<ValueObject>>
        String value
        +of(String)$ NoteText
    }
    class Note_created {
        <<DomainEvent>>
        NoteId id
        NoteText text
    }
    class Note_deleted {
        <<DomainEvent>>
        NoteId id
    }
    class Note_removal {
        <<DomainService>>
        NoteRepository notes
        DomainEvents events
        +handle(Delete_note) void
    }
    class Occurrences {
        <<ValueObject>>
        long value
    }
    class RecordActivity {
        <<UseCases>>
        +execute(Record_activity) void
    }
    class Record_activity {
        <<Command>>
        NoteId note
    }
    class Record_created_notes {
        <<UseCases>>
        +on(Note_created) void
    }
    Activity *-- ActivityId
    Activity *-- CountedNotes
    Activity ..> DomainEvents
    Activity ..> Record_activity
    ActivityRepository ..> Activity
    Activity_recorded *-- Occurrences
    CountedNotes *-- NoteId
    CountedNotes ..> NoteId
    CountedNotes ..> Occurrences
    CreateNote --> DomainEvents
    CreateNote --> NoteRepository
    CreateNote ..> Create_note
    CreateNote ..> Note
    Create_note *-- NoteText
    DeleteNote --> Note_removal
    DeleteNote ..> Delete_note
    Delete_note *-- NoteId
    DomainEvents ..> Activity_recorded
    DomainEvents ..> Note_created
    DomainEvents ..> Note_deleted
    ListNotes --> NoteRepository
    ListNotes ..> Note
    Note *-- NoteId
    Note *-- NoteText
    Note ..> Create_note
    Note ..> DomainEvents
    Note ..> NoteId
    NoteRepository ..> Note
    NoteRepository ..> NoteId
    Note_created *-- NoteId
    Note_created *-- NoteText
    Note_deleted *-- NoteId
    Note_removal *-- DomainEvents
    Note_removal *-- NoteRepository
    Note_removal ..> Delete_note
    RecordActivity --> ActivityRepository
    RecordActivity --> DomainEvents
    RecordActivity ..> Record_activity
    Record_activity *-- NoteId
    Record_created_notes --> RecordActivity
    Record_created_notes ..> Note_created
```

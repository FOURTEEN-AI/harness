# Domain model

Generated from the classes of `de.fourteen.notes.domain` by `DomainModelTest`; do not edit.
The pre-commit hook regenerates it. By hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'`,
then commit this file. `./gradlew build` fails while it differs.

A solid diamond is a field (the whole holds the part), a dashed arrow is a use in the
signature of an operation. The building block is the `<<stereotype>>`.

```mermaid
classDiagram
    class CreateNote {
        <<UseCases>>
        +Create_note(NoteText) Note
    }
    class CreationRecordId {
        <<ValueObject>>
        long value
    }
    class CreationRecording {
        <<UseCases>>
        +Record_creation(NoteId) void
    }
    class CreationRepository {
        <<Repository>>
        +current() Creation_record
        +save(Creation_record) void
    }
    class Creation_record {
        <<AggregateRoot>>
        CreationRecordId id
        RecordedNotes recordedNotes
        +Record_creation(NoteId, DomainEvents) void
        +createdNotes() Collection~NoteId~
        +id() CreationRecordId
        +totalOccurrences() Occurrences
    }
    class Creation_recorded {
        <<DomainEvent>>
        Occurrences total
    }
    class DeleteNote {
        <<UseCases>>
        +Delete_note(NoteId) void
    }
    class DomainEvents {
        <<Port>>
        +publish(Note_created) void
        +publish(Note_deleted) void
        +publish(Creation_recorded) void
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
        +Create_note(NoteText, NoteId, DomainEvents)$ Note
        +createdAt() OffsetDateTime
        +id() NoteId
        +text() NoteText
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
        NoteId noteId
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
        +Delete_note(NoteId) void
    }
    class Occurrences {
        <<ValueObject>>
        long value
    }
    class Record_created_notes {
        <<UseCases>>
        +on(Note_created) void
    }
    class RecordedNotes {
        <<ValueObject>>
        Set~NoteId~ notes
        +contains(NoteId) boolean
        +total() Occurrences
        +with(NoteId) RecordedNotes
    }
    CreateNote --> DomainEvents
    CreateNote --> NoteRepository
    CreateNote ..> Note
    CreateNote ..> NoteText
    CreationRecording --> CreationRepository
    CreationRecording --> DomainEvents
    CreationRecording ..> NoteId
    CreationRepository ..> Creation_record
    Creation_record *-- CreationRecordId
    Creation_record *-- RecordedNotes
    Creation_record ..> CreationRecordId
    Creation_record ..> DomainEvents
    Creation_record ..> NoteId
    Creation_record ..> Occurrences
    Creation_recorded *-- Occurrences
    DeleteNote --> Note_removal
    DeleteNote ..> NoteId
    DomainEvents ..> Creation_recorded
    DomainEvents ..> Note_created
    DomainEvents ..> Note_deleted
    ListNotes --> NoteRepository
    ListNotes ..> Note
    Note *-- NoteId
    Note *-- NoteText
    Note ..> DomainEvents
    Note ..> NoteId
    Note ..> NoteText
    NoteRepository ..> Note
    NoteRepository ..> NoteId
    Note_created *-- NoteId
    Note_created *-- NoteText
    Note_deleted *-- NoteId
    Note_removal *-- DomainEvents
    Note_removal *-- NoteRepository
    Note_removal ..> NoteId
    Record_created_notes --> CreationRecording
    Record_created_notes ..> Note_created
    RecordedNotes *-- NoteId
    RecordedNotes ..> NoteId
    RecordedNotes ..> Occurrences
```

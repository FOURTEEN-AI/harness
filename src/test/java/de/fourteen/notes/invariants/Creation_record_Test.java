package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.domain.CreationRecordId;
import de.fourteen.notes.domain.Creation_record;
import de.fourteen.notes.domain.Creation_recorded;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.Occurrences;
import de.fourteen.notes.domain.RecordedNotes;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Creation_record_Test {

    @Nested
    class note_counts_once {

        private DomainEventsFake domainEventsFake;
        private Creation_record creationRecord;

        @BeforeEach
        void setUp() {
            domainEventsFake = new DomainEventsFake();
            creationRecord =
                    new Creation_record(new CreationRecordId(1), new RecordedNotes(Set.of()));
        }

        @Test
        void a_note_reported_twice_is_counted_once() {
            NoteId noteId = new NoteId(1);

            creationRecord.Record_creation(noteId, domainEventsFake);
            creationRecord.Record_creation(noteId, domainEventsFake);

            assertThat(creationRecord.totalOccurrences()).isEqualTo(new Occurrences(1));
            assertThat(domainEventsFake.published())
                    .containsExactly(new Creation_recorded(new Occurrences(1)));
        }

        @Test
        void two_notes_are_counted_twice() {
            NoteId noteId1 = new NoteId(1);
            NoteId noteId2 = new NoteId(2);

            creationRecord.Record_creation(noteId1, domainEventsFake);
            creationRecord.Record_creation(noteId2, domainEventsFake);

            assertThat(creationRecord.totalOccurrences()).isEqualTo(new Occurrences(2));
        }
    }
}

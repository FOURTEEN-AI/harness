package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.application.CreationRecording;
import de.fourteen.notes.application.Record_created_notes;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteText;
import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.domain.Occurrences;
import org.junit.jupiter.api.Test;

/** Invariant double delivery changes nothing of the policy Record created notes. */
class Record_created_notes_Test {

    private final InMemoryCreationRepository creations = new InMemoryCreationRepository();
    private final DomainEventsFake events = new DomainEventsFake();
    private final Record_created_notes policy =
            new Record_created_notes(new CreationRecording(creations, events));

    @Test
    void delivered_twice_the_note_is_counted_once() {
        Note_created event = new Note_created(new NoteId(1), new NoteText("x"));

        policy.on(event);
        policy.on(event);

        assertThat(creations.current().totalOccurrences()).isEqualTo(new Occurrences(1));
        assertThat(events.published()).hasSize(1);
    }
}

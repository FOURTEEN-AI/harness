package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notes.acceptance.InMemoryNoteRepository;
import de.fourteen.notes.domain.Create_note;
import de.fourteen.notes.domain.Delete_note;
import de.fourteen.notes.domain.DomainException;
import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteText;
import de.fourteen.notes.domain.Note_deleted;
import de.fourteen.notes.domain.Note_removal;
import org.junit.jupiter.api.Test;

/** Invariant unknown-note-is-not-found of the decider Note removal. */
class Note_removal_Test {

    private final InMemoryNoteRepository notes = new InMemoryNoteRepository();
    private final RecordingEvents events = new RecordingEvents();
    private final Note_removal removal = new Note_removal(notes, events);

    @Test
    void an_unknown_note_is_not_found_and_sends_no_event() {
        assertThatThrownBy(() -> removal.handle(new Delete_note(new NoteId(4711))))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.NOT_FOUND));
        assertThat(events.published()).isEmpty();
    }

    @Test
    void a_known_note_is_removed_and_the_event_says_so() {
        Note note = Note.handle(new Create_note(new NoteText("x")), notes.nextId(), events);
        notes.add(note);
        events.published().clear();

        removal.handle(new Delete_note(note.id()));

        assertThat(notes.newestFirst()).isEmpty();
        assertThat(events.published()).containsExactly(new Note_deleted(note.id()));
    }
}

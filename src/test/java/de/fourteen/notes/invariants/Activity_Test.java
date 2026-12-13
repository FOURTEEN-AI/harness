package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.domain.Activity;
import de.fourteen.notes.domain.ActivityId;
import de.fourteen.notes.domain.Activity_recorded;
import de.fourteen.notes.domain.CountedNotes;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.Occurrences;
import de.fourteen.notes.domain.Record_activity;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Invariant note-counts-once of the decider Activity. */
class Activity_Test {

    private final RecordingEvents events = new RecordingEvents();
    private final Activity empty = new Activity(ActivityId.single(), new CountedNotes(Set.of()));

    @Test
    void a_note_reported_twice_is_counted_once() {
        Record_activity command = new Record_activity(new NoteId(1));

        Activity once = empty.handle(command, events);
        Activity twice = once.handle(command, events);

        assertThat(twice).isEqualTo(once);
        assertThat(twice.counted().total()).isEqualTo(new Occurrences(1));
        assertThat(events.published()).containsExactly(new Activity_recorded(new Occurrences(1)));
    }

    @Test
    void two_notes_are_counted_twice() {
        Activity two =
                empty.handle(new Record_activity(new NoteId(1)), events)
                        .handle(new Record_activity(new NoteId(2)), events);

        assertThat(two.counted().total()).isEqualTo(new Occurrences(2));
    }
}

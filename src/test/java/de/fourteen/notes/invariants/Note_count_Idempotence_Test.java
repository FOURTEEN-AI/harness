package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.application.CreateNote;
import de.fourteen.notes.domain.Create_note;
import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteText;
import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.infrastructure.Note_count;
import java.time.Duration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Invariant double-delivery-changes-nothing of the read model Note count. */
@SpringBootTest
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Note_count_Idempotence_Test {

    @Autowired CreateNote createNote;
    @Autowired Note_count noteCount;

    @Test
    void delivered_twice_the_projection_leaves_the_state_as_it_is() {
        long before = noteCount.count();
        Note note = createNote.execute(new Create_note(new NoteText("counted")));
        Note_created event = new Note_created(note.id(), note.text());

        noteCount.on(event);
        noteCount.on(event);

        // The outbox delivers the same event as well, once or more; the count is one more.
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(noteCount.count()).isEqualTo(before + 1));
        noteCount.on(event);
        assertThat(noteCount.count()).isEqualTo(before + 1);
    }
}

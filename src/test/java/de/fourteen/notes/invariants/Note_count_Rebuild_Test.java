package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.application.CreateNote;
import de.fourteen.notes.application.DeleteNote;
import de.fourteen.notes.domain.Create_note;
import de.fourteen.notes.domain.Delete_note;
import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteText;
import de.fourteen.notes.infrastructure.Note_count;
import java.time.Duration;
import java.util.List;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariant rebuild-equals-projection of the read model Note count. */
@SpringBootTest
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Note_count_Rebuild_Test {

    @Autowired CreateNote createNote;
    @Autowired DeleteNote deleteNote;
    @Autowired Note_count noteCount;
    @Autowired JdbcClient jdbc;

    @Test
    void the_rebuild_from_the_notes_gives_the_state_of_the_projection() {
        Note kept = createNote.execute(new Create_note(new NoteText("kept")));
        Note removed = createNote.execute(new Create_note(new NoteText("removed")));
        deleteNote.execute(new Delete_note(removed.id()));

        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(projected()).isEqualTo(existing()));
        List<Long> projection = projected();
        assertThat(projection).contains(kept.id().value()).doesNotContain(removed.id().value());

        noteCount.rebuild();

        assertThat(projected()).isEqualTo(projection);
    }

    private List<Long> projected() {
        return jdbc.sql("select note_id from note_count_entry order by note_id")
                .query(Long.class)
                .list();
    }

    private List<Long> existing() {
        return jdbc.sql("select id from note order by id").query(Long.class).list();
    }
}

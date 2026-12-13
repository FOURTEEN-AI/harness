package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.application.NotizEntfernen;
import de.fourteen.notes.application.NotizErstellen;
import de.fourteen.notes.domain.Notiz;
import de.fourteen.notes.domain.Notiztext;
import de.fourteen.notes.infrastructure.Notizenzahl;
import java.time.Duration;
import java.util.List;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Invariante rebuild: Neuaufbau gleich Projektion, am Read Model Notizenzahl. */
@SpringBootTest
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Notizenzahl_Neuaufbau_Test {

    @Autowired NotizErstellen createNote;
    @Autowired NotizEntfernen deleteNote;
    @Autowired Notizenzahl noteCount;
    @Autowired JdbcClient jdbc;

    @Test
    void the_rebuild_from_the_notes_gives_the_state_of_the_projection() {
        Notiz kept = createNote.Notiz_erstellen(new Notiztext("kept"));
        Notiz removed = createNote.Notiz_erstellen(new Notiztext("removed"));
        deleteNote.Notiz_entfernen(removed.id());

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

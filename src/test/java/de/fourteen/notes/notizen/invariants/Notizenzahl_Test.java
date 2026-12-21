package de.fourteen.notes.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.application.NotizEntfernen;
import de.fourteen.notes.notizen.application.NotizErstellen;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import de.fourteen.notes.notizen.infrastructure.Notizenzahl;
import java.time.Duration;
import java.util.List;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(
        properties = {"spring.security.user.name=test", "spring.security.user.password=secret"})
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Notizenzahl_Test {

    @Nested
    class doppelte_zustellung_aendert_nichts {

        @Autowired NotizErstellen createNote;
        @Autowired Notizenzahl noteCount;
        @Autowired JdbcClient jdbc;

        @Test
        void delivered_twice_the_projection_leaves_the_state_as_it_is() {
            Notiz note = createNote.Notiz_erstellen(new Notiztext("counted"));
            Notiz_erstellt event = new Notiz_erstellt(note.id().value(), note.text().value());

            noteCount.on(event);
            noteCount.on(event);

            // The outbox delivers the same event as well, once or more; the note is counted once.
            // Only the entry of this note counts: other deliveries may be under way.
            Awaitility.await()
                    .atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(entries(note)).isEqualTo(1));
            noteCount.on(event);
            assertThat(entries(note)).isEqualTo(1);
        }

        private long entries(Notiz note) {
            return jdbc.sql("select count(*) from note_count_entry where note_id = :id")
                    .param("id", note.id().value())
                    .query(Long.class)
                    .single();
        }
    }

    @Nested
    class neuaufbau_gleich_projektion {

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
}

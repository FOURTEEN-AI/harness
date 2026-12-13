package de.fourteen.notes.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.application.NotizErstellen;
import de.fourteen.notes.domain.Notiz;
import de.fourteen.notes.domain.Notiz_erstellt;
import de.fourteen.notes.domain.Notiztext;
import de.fourteen.notes.infrastructure.Notizenzahl;
import java.time.Duration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Invariante: doppelte Zustellung ändert nichts, am Read Model Notizenzahl. */
@SpringBootTest
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Notizenzahl_Idempotenz_Test {

    @Autowired NotizErstellen createNote;
    @Autowired Notizenzahl noteCount;

    @Test
    void delivered_twice_the_projection_leaves_the_state_as_it_is() {
        long before = noteCount.count();
        Notiz note = createNote.Notiz_erstellen(new Notiztext("counted"));
        Notiz_erstellt event = new Notiz_erstellt(note.id(), note.text());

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

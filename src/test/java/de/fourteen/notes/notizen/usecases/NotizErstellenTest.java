package de.fourteen.notes.notizen.usecases;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.acceptance.InMemoryNotizRepository;
import de.fourteen.notes.notizen.application.NotizErstellen;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import de.fourteen.notes.notizen.invariants.DomainEventsFake;
import org.junit.jupiter.api.Test;

class NotizErstellenTest {

    private final InMemoryNotizRepository notizen = new InMemoryNotizRepository();
    private final DomainEventsFake events = new DomainEventsFake();

    @Test
    void the_note_is_stored_and_the_event_is_sent() {
        Notiz note = new NotizErstellen(notizen, events).Notiz_erstellen(new Notiztext("x"));

        assertThat(notizen.newestFirst()).containsExactly(note);
        assertThat(events.published()).containsExactly(new Notiz_erstellt(note.id().value(), "x"));
    }
}

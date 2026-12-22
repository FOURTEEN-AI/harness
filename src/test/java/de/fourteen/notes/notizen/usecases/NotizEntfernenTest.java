package de.fourteen.notes.notizen.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notes.notizen.acceptance.InMemoryNotizRepository;
import de.fourteen.notes.notizen.application.NotizEntfernen;
import de.fourteen.notes.notizen.domain.DomainException;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notizentfernung;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.events.Notiz_entfernt;
import de.fourteen.notes.notizen.invariants.DomainEventsFake;
import org.junit.jupiter.api.Test;

class NotizEntfernenTest {

    private final InMemoryNotizRepository notizen = new InMemoryNotizRepository();
    private final DomainEventsFake events = new DomainEventsFake();
    private final NotizEntfernen useCase = new NotizEntfernen(new Notizentfernung(notizen), events);

    @Test
    void the_note_is_removed_and_the_event_is_sent() {
        Notiz note = Notiz.Notiz_erstellen(new Notiztext("x"), notizen.nextId()).notiz();
        notizen.add(note);

        useCase.Notiz_entfernen(note.id());

        assertThat(notizen.newestFirst()).isEmpty();
        assertThat(events.published()).containsExactly(new Notiz_entfernt(note.id().value()));
    }

    @Test
    void an_unknown_note_sends_no_event() {
        assertThatThrownBy(() -> useCase.Notiz_entfernen(new NotizId(4711)))
                .isInstanceOf(DomainException.class);

        assertThat(events.published()).isEmpty();
    }
}

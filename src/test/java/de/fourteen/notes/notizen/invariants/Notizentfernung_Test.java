package de.fourteen.notes.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notes.notizen.acceptance.InMemoryNotizRepository;
import de.fourteen.notes.notizen.domain.DomainException;
import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.Notizentfernung;
import de.fourteen.notes.notizen.domain.Notiztext;
import de.fourteen.notes.notizen.events.Notiz_entfernt;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Notizentfernung_Test {

    private final InMemoryNotizRepository notizen = new InMemoryNotizRepository();
    private final Notizentfernung removal = new Notizentfernung(notizen);

    @Nested
    class unbekannte_notiz_wird_nicht_gefunden {

        @Test
        void an_unknown_note_is_not_found_and_sends_no_event() {
            assertThatThrownBy(() -> removal.Notiz_entfernen(new NotizId(4711)))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.NOT_FOUND));
            assertThat(notizen.newestFirst()).isEmpty();
        }
    }

    @Test
    void a_known_note_is_removed_and_the_event_says_so() {
        Notiz note = Notiz.Notiz_erstellen(new Notiztext("x"), notizen.nextId()).notiz();
        notizen.add(note);

        Notiz_entfernt event = removal.Notiz_entfernen(note.id());

        assertThat(notizen.newestFirst()).isEmpty();
        assertThat(event).isEqualTo(new Notiz_entfernt(note.id().value()));
    }
}

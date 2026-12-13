package de.fourteen.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notizen.acceptance.InMemoryNotizRepository;
import de.fourteen.notizen.domain.DomainException;
import de.fourteen.notizen.domain.Notiz;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notiz_entfernt;
import de.fourteen.notizen.domain.Notizentfernung;
import de.fourteen.notizen.domain.Notiztext;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Notizentfernung_Test {

    private final InMemoryNotizRepository notizen = new InMemoryNotizRepository();
    private final DomainEventsFake events = new DomainEventsFake();
    private final Notizentfernung removal = new Notizentfernung(notizen, events);

    @Nested
    class unbekannte_notiz_wird_nicht_gefunden {

        @Test
        void an_unknown_note_is_not_found_and_sends_no_event() {
            assertThatThrownBy(() -> removal.Notiz_entfernen(new NotizId(4711)))
                    .isInstanceOfSatisfying(
                            DomainException.class,
                            e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.NOT_FOUND));
            assertThat(events.published()).isEmpty();
        }
    }

    @Test
    void a_known_note_is_removed_and_the_event_says_so() {
        Notiz note = Notiz.Notiz_erstellen(new Notiztext("x"), notizen.nextId(), events);
        notizen.add(note);
        events.published().clear();

        removal.Notiz_entfernen(note.id());

        assertThat(notizen.newestFirst()).isEmpty();
        assertThat(events.published()).containsExactly(new Notiz_entfernt(note.id()));
    }
}

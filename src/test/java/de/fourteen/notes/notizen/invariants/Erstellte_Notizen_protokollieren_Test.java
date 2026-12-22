package de.fourteen.notes.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.application.Erstellte_Notizen_protokollieren;
import de.fourteen.notes.notizen.application.ErstellungProtokollieren;
import de.fourteen.notes.notizen.domain.Anzahl;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erstellte_Notizen_protokollieren_Test {

    @Nested
    class doppelte_zustellung_aendert_nichts {
        private final InMemoryErstellungsprotokollRepository creations =
                new InMemoryErstellungsprotokollRepository();
        private final DomainEventsFake events = new DomainEventsFake();
        private final Erstellte_Notizen_protokollieren policy =
                new Erstellte_Notizen_protokollieren(
                        new ErstellungProtokollieren(creations, events));

        @Test
        void delivered_twice_the_note_is_counted_once() {
            Notiz_erstellt event = new Notiz_erstellt(1, "x");

            policy.on(event);
            policy.on(event);

            assertThat(creations.current().gesamtzahl()).isEqualTo(new Anzahl(1));
            assertThat(creations.current().erstellteNotizen()).containsExactly(new NotizId(1));
            assertThat(events.published()).hasSize(1);
        }
    }
}

package de.fourteen.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notizen.application.Erstellte_Notizen_protokollieren;
import de.fourteen.notizen.application.ErstellungProtokollieren;
import de.fourteen.notizen.domain.Anzahl;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.Notiz_erstellt;
import de.fourteen.notizen.domain.Notiztext;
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
            Notiz_erstellt event = new Notiz_erstellt(new NotizId(1), new Notiztext("x"));

            policy.on(event);
            policy.on(event);

            assertThat(creations.current().gesamtzahl()).isEqualTo(new Anzahl(1));
            assertThat(events.published()).hasSize(1);
        }
    }
}

package de.fourteen.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.erinnerungen.application.ErinnerungenVerwerfen;
import de.fourteen.erinnerungen.application.Erinnerungen_zu_entfernter_Notiz_verwerfen;
import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.Erinnerung_verworfen;
import de.fourteen.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notizen.domain.Notiz_entfernt;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erinnerungen_zu_entfernter_Notiz_verwerfen_Test {

    @Nested
    class doppelte_zustellung_aendert_nichts {

        @Test
        void delivered_twice_the_reminders_are_discarded_once() {
            InMemoryErinnerungRepository repository = new InMemoryErinnerungRepository();
            DomainEventsFake events = new DomainEventsFake();
            Erinnerung e =
                    new Erinnerung(
                            repository.nextId(),
                            new Erinnerungsziel(
                                    new NotizId(5), new Zeitpunkt(Instant.now().plusSeconds(60))));
            repository.add(e);
            var policy =
                    new Erinnerungen_zu_entfernter_Notiz_verwerfen(
                            new ErinnerungenVerwerfen(
                                    new Erinnerungsverwerfung(repository), events));
            var ereignis = new Notiz_entfernt(new de.fourteen.notizen.domain.NotizId(5));

            policy.on(ereignis);
            policy.on(ereignis);

            assertThat(repository.erinnerungen).isEmpty();
            assertThat(events.published).containsExactly(new Erinnerung_verworfen(e.id()));
        }
    }
}

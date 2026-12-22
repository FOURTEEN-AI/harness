package de.fourteen.notes.erinnerungen.usecases;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.erinnerungen.application.ErinnerungPlanen;
import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.invariants.DomainEventsFake;
import de.fourteen.notes.erinnerungen.invariants.InMemoryErinnerungRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ErinnerungPlanenTest {

    private final InMemoryErinnerungRepository erinnerungen = new InMemoryErinnerungRepository();
    private final DomainEventsFake events = new DomainEventsFake();

    @Test
    void the_reminder_is_stored_and_the_event_is_sent() {
        Instant time = Instant.now().plusSeconds(3600);
        Erinnerungsziel ziel = new Erinnerungsziel(new NotizId(5), new Zeitpunkt(time));

        new ErinnerungPlanen(erinnerungen, events).Erinnerung_planen(ziel);

        assertThat(erinnerungen.erinnerungen()).extracting(Erinnerung::ziel).containsExactly(ziel);
        assertThat(events.published()).containsExactly(new Erinnerung_geplant(1, 5, time));
    }
}

package de.fourteen.notes.erinnerungen.usecases;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.erinnerungen.application.GeplanteErinnerungenAuflisten;
import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungId;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class GeplanteErinnerungenAuflistenTest {

    @Test
    void the_planned_reminders_come_as_the_view_gives_them() {
        Erinnerung early = reminder(2, 60);
        Erinnerung late = reminder(1, 120);

        assertThat(new GeplanteErinnerungenAuflisten(() -> List.of(early, late)).all())
                .containsExactly(early, late);
    }

    private static Erinnerung reminder(long id, long seconds) {
        return new Erinnerung(
                new ErinnerungId(id),
                new Erinnerungsziel(
                        new NotizId(5), new Zeitpunkt(Instant.now().plusSeconds(seconds))));
    }
}

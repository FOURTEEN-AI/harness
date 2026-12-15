package de.fourteen.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.erinnerungen.domain.DomainException;
import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.ErinnerungId;
import de.fourteen.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
import de.fourteen.erinnerungen.events.Erinnerung_geplant;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erinnerung_Test {

    private final NotizId notiz = new NotizId(1);
    private final ErinnerungId id = new ErinnerungId(7);

    @Nested
    class zeitpunkt_liegt_in_der_zukunft {

        @Test
        void a_time_in_the_past_is_rejected() {
            Zeitpunkt vergangen = new Zeitpunkt(Instant.now().minus(Duration.ofMinutes(1)));

            assertThatThrownBy(() ->
                            Erinnerung.Erinnerung_planen(new Erinnerungsziel(notiz, vergangen), id))
                    .isInstanceOf(DomainException.class);
        }

        @Test
        void a_time_in_the_future_is_planned_and_the_event_says_so() {
            Zeitpunkt kommend = new Zeitpunkt(Instant.now().plus(Duration.ofHours(1)));

            Erinnerung.Entscheidung entscheidung =
                    Erinnerung.Erinnerung_planen(new Erinnerungsziel(notiz, kommend), id);

            assertThat(entscheidung.erinnerung().ziel().zeitpunkt()).isEqualTo(kommend);
            assertThat(entscheidung.ereignis())
                    .isEqualTo(new Erinnerung_geplant(id.value(), notiz.value(), kommend.wert()));
        }
    }
}

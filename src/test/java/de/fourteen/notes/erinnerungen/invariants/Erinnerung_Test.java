package de.fourteen.notes.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.fourteen.notes.erinnerungen.domain.DomainException;
import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.ErinnerungId;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import java.time.Duration;
import java.time.Instant;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Group;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erinnerung_Test {

    private final NotizId notiz = new NotizId(1);
    private final ErinnerungId id = new ErinnerungId(7);

    @Nested
    @Group
    class zeitpunkt_liegt_in_der_zukunft {

        // A margin around now keeps the property free of the clock running between the draw and the
        // call.
        @Provide
        Arbitrary<Instant> past() {
            return Arbitraries.longs()
                    .between(-10L * 365 * 24 * 3600, -1)
                    .map(seconds -> Instant.now().plusSeconds(seconds));
        }

        @Provide
        Arbitrary<Instant> future() {
            return Arbitraries.longs()
                    .between(60, 10L * 365 * 24 * 3600)
                    .map(seconds -> Instant.now().plusSeconds(seconds));
        }

        @Property
        void every_time_that_is_not_in_the_future_is_rejected(@ForAll("past") Instant time) {
            assertThatThrownBy(() ->
                            Erinnerung.Erinnerung_planen(
                                    new Erinnerungsziel(notiz, new Zeitpunkt(time)), id))
                    .isInstanceOf(DomainException.class);
        }

        @Property
        void every_time_in_the_future_is_planned_for_exactly_that_time(
                @ForAll("future") Instant time) {
            Erinnerung.Entscheidung entscheidung =
                    Erinnerung.Erinnerung_planen(
                            new Erinnerungsziel(notiz, new Zeitpunkt(time)), id);

            assertThat(entscheidung.erinnerung().ziel().zeitpunkt().wert()).isEqualTo(time);
            assertThat(entscheidung.ereignis())
                    .isEqualTo(new Erinnerung_geplant(id.value(), notiz.value(), time));
        }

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

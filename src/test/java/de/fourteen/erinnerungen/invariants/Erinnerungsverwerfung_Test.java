package de.fourteen.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.erinnerungen.domain.Erinnerung;
import de.fourteen.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
import de.fourteen.erinnerungen.events.Erinnerung_verworfen;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erinnerungsverwerfung_Test {

    private final InMemoryErinnerungRepository repository = new InMemoryErinnerungRepository();
    private final Erinnerungsverwerfung verwerfung = new Erinnerungsverwerfung(repository);

    private Erinnerung plane(NotizId notiz) {
        Erinnerung e =
                new Erinnerung(
                        repository.nextId(),
                        new Erinnerungsziel(notiz, new Zeitpunkt(Instant.now().plusSeconds(60))));
        repository.add(e);
        return e;
    }

    @Nested
    class nur_erinnerungen_der_notiz {

        @Test
        void only_the_reminders_of_the_note_are_discarded() {
            Erinnerung a = plane(new NotizId(1));
            Erinnerung b = plane(new NotizId(1));
            Erinnerung fremd = plane(new NotizId(2));

            var ereignisse = verwerfung.Erinnerungen_verwerfen(new NotizId(1));

            assertThat(repository.erinnerungen).containsExactly(fremd);
            assertThat(ereignisse)
                    .containsExactly(
                            new Erinnerung_verworfen(a.id().value()),
                            new Erinnerung_verworfen(b.id().value()));
        }

        @Test
        void without_reminders_no_event_is_sent() {
            plane(new NotizId(2));

            var ereignisse = verwerfung.Erinnerungen_verwerfen(new NotizId(1));

            assertThat(ereignisse).isEmpty();
        }
    }
}

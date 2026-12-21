package de.fourteen.notes.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.erinnerungen.domain.Erinnerung;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsverwerfung;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import java.time.Instant;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Group;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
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
    @Group
    class nur_erinnerungen_der_notiz {

        @Property
        void exactly_the_reminders_of_the_note_go_and_each_says_so(
                @ForAll @Size(max = 30) List<@IntRange(min = 1, max = 5) Integer> notes,
                @ForAll @IntRange(min = 1, max = 5) int discarded) {
            InMemoryErinnerungRepository repo = new InMemoryErinnerungRepository();
            Erinnerungsverwerfung service = new Erinnerungsverwerfung(repo);
            for (int note : notes) {
                repo.add(
                        new Erinnerung(
                                repo.nextId(),
                                new Erinnerungsziel(
                                        new NotizId(note),
                                        new Zeitpunkt(Instant.now().plusSeconds(60)))));
            }
            List<Erinnerung> before = List.copyOf(repo.erinnerungen);

            var events = service.Erinnerungen_verwerfen(new NotizId(discarded));

            List<Erinnerung> own =
                    before.stream().filter(e -> e.ziel().notiz().value() == discarded).toList();
            assertThat(events)
                    .containsExactlyElementsOf(
                            own.stream()
                                    .map(e -> new Erinnerung_verworfen(e.id().value()))
                                    .toList());
            assertThat(repo.erinnerungen)
                    .containsExactlyElementsOf(
                            before.stream().filter(e -> !own.contains(e)).toList());
            // A second discard finds nothing more: no event.
            assertThat(service.Erinnerungen_verwerfen(new NotizId(discarded))).isEmpty();
        }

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

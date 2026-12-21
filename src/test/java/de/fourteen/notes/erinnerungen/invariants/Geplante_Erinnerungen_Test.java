package de.fourteen.notes.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.erinnerungen.application.ErinnerungPlanen;
import de.fourteen.notes.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.notes.erinnerungen.domain.NotizId;
import de.fourteen.notes.erinnerungen.domain.Zeitpunkt;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.infrastructure.Geplante_Erinnerungen;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(
        properties = {"spring.security.user.name=test", "spring.security.user.password=secret"})
@org.springframework.context.annotation.Import(de.fourteen.notes.TestcontainersConfiguration.class)
class Geplante_Erinnerungen_Test {

    @Autowired ErinnerungPlanen planen;
    @Autowired Geplante_Erinnerungen geplante;
    @Autowired JdbcClient jdbc;

    private static final AtomicLong NOTIZEN = new AtomicLong(System.nanoTime());

    /** A note id no other test uses, so the rows of this test are the only ones with it. */
    private static long eigeneNotiz() {
        return NOTIZEN.incrementAndGet();
    }

    private void plane(long notiz) {
        planen.Erinnerung_planen(
                new Erinnerungsziel(
                        new NotizId(notiz), new Zeitpunkt(Instant.now().plusSeconds(3600))));
    }

    private void wartetAufDieZustellung(long notiz) {
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(geplante.count(notiz)).isEqualTo(1));
    }

    @Nested
    class doppelte_zustellung_aendert_nichts {

        @Test
        void delivered_twice_the_projection_leaves_the_state_as_it_is() {
            long notiz = eigeneNotiz();
            plane(notiz);
            // Only the outbox projects here: the test waits for its delivery.
            wartetAufDieZustellung(notiz);
            long id =
                    jdbc.sql("select id from reminder where note_id = :n")
                            .param("n", notiz)
                            .query(Long.class)
                            .single();
            var event = new Erinnerung_geplant(id, notiz, Instant.now());

            geplante.on(event);
            geplante.on(event);

            assertThat(geplante.count(notiz)).isEqualTo(1);
        }
    }

    @Nested
    class neuaufbau_gleich_projektion {

        @Test
        void the_rebuild_gives_the_state_of_the_projection() {
            long notiz = eigeneNotiz();
            plane(notiz);
            wartetAufDieZustellung(notiz);
            List<Long> projected = rows(notiz);

            geplante.rebuild();

            assertThat(rows(notiz)).isEqualTo(projected).hasSize(1);
        }

        private List<Long> rows(long notiz) {
            return jdbc.sql(
                            "select reminder_id from planned_reminder where note_id = :n order by 1")
                    .param("n", notiz)
                    .query(Long.class)
                    .list();
        }
    }
}

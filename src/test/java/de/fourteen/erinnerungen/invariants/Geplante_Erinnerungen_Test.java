package de.fourteen.erinnerungen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.erinnerungen.application.ErinnerungPlanen;
import de.fourteen.erinnerungen.domain.Erinnerung_geplant;
import de.fourteen.erinnerungen.domain.Erinnerungsziel;
import de.fourteen.erinnerungen.domain.NotizId;
import de.fourteen.erinnerungen.domain.Zeitpunkt;
import de.fourteen.erinnerungen.infrastructure.Geplante_Erinnerungen;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest(classes = de.fourteen.notizen.NotesApplication.class)
@org.springframework.context.annotation.Import(
        de.fourteen.notizen.TestcontainersConfiguration.class)
class Geplante_Erinnerungen_Test {

    @Autowired ErinnerungPlanen planen;
    @Autowired Geplante_Erinnerungen geplante;
    @Autowired JdbcClient jdbc;

    private Erinnerung_geplant plane(long notiz) {
        planen.Erinnerung_planen(
                new Erinnerungsziel(
                        new NotizId(notiz), new Zeitpunkt(Instant.now().plusSeconds(3600))));
        long id =
                jdbc.sql("select max(id) from reminder where note_id = :n")
                        .param("n", notiz)
                        .query(Long.class)
                        .single();
        var e =
                new Erinnerung_geplant(
                        new de.fourteen.erinnerungen.domain.ErinnerungId(id),
                        new Erinnerungsziel(new NotizId(notiz), new Zeitpunkt(Instant.now())));
        return e;
    }

    @Nested
    class doppelte_zustellung_aendert_nichts {

        @Test
        void delivered_twice_the_projection_leaves_the_state_as_it_is() {
            Erinnerung_geplant event = plane(9001);

            geplante.on(event);
            geplante.on(event);

            // The outbox delivers the same event as well, once or more; there is one row.
            Awaitility.await()
                    .atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(geplante.count(9001)).isEqualTo(1));
            geplante.on(event);
            assertThat(geplante.count(9001)).isEqualTo(1);
        }
    }

    @Nested
    class neuaufbau_gleich_projektion {

        @Test
        void the_rebuild_gives_the_state_of_the_projection() {
            geplante.on(plane(9002));
            Awaitility.await()
                    .atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(rows(9002)).hasSize(1));
            List<Long> projected = rows(9002);

            geplante.rebuild();

            assertThat(rows(9002)).isEqualTo(projected).hasSize(1);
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

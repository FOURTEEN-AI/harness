package de.fourteen.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notizen.domain.Anzahl;
import de.fourteen.notizen.domain.Erstellung_protokolliert;
import de.fourteen.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notizen.domain.ErstellungsprotokollId;
import de.fourteen.notizen.domain.NotizId;
import de.fourteen.notizen.domain.ProtokollierteNotizen;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erstellungsprotokoll_Test {

    @Nested
    class notiz_zaehlt_einmal {

        private Erstellungsprotokoll creationRecord;

        @BeforeEach
        void setUp() {
            creationRecord =
                    new Erstellungsprotokoll(
                            new ErstellungsprotokollId(1), new ProtokollierteNotizen(Set.of()));
        }

        @Test
        void a_note_reported_twice_is_counted_once() {
            NotizId notizId = new NotizId(1);

            Optional<Erstellung_protokolliert> first =
                    creationRecord.Erstellung_protokollieren(notizId);
            Optional<Erstellung_protokolliert> second =
                    creationRecord.Erstellung_protokollieren(notizId);

            assertThat(creationRecord.gesamtzahl()).isEqualTo(new Anzahl(1));
            assertThat(first).contains(new Erstellung_protokolliert(new Anzahl(1)));
            assertThat(second).isEmpty();
        }

        @Test
        void two_notes_are_counted_twice() {
            NotizId noteId1 = new NotizId(1);
            NotizId noteId2 = new NotizId(2);

            creationRecord.Erstellung_protokollieren(noteId1);
            creationRecord.Erstellung_protokollieren(noteId2);

            assertThat(creationRecord.gesamtzahl()).isEqualTo(new Anzahl(2));
        }
    }
}

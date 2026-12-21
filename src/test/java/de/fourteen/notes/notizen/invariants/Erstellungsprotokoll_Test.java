package de.fourteen.notes.notizen.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.domain.Anzahl;
import de.fourteen.notes.notizen.domain.Erstellungsprotokoll;
import de.fourteen.notes.notizen.domain.ErstellungsprotokollId;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.ProtokollierteNotizen;
import de.fourteen.notes.notizen.events.Erstellung_protokolliert;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.jqwik.api.ForAll;
import net.jqwik.api.Group;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class Erstellungsprotokoll_Test {

    @Nested
    @Group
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
            assertThat(first).contains(new Erstellung_protokolliert(1));
            assertThat(second).isEmpty();
        }

        @Test
        void the_record_keeps_its_identity_and_names_the_reported_notes() {
            creationRecord.Erstellung_protokollieren(new NotizId(7));

            assertThat(creationRecord.id().value()).isEqualTo(1);
            assertThat(creationRecord.erstellteNotizen()).containsExactly(new NotizId(7));
        }

        @Test
        void two_notes_are_counted_twice() {
            NotizId noteId1 = new NotizId(1);
            NotizId noteId2 = new NotizId(2);

            creationRecord.Erstellung_protokollieren(noteId1);
            creationRecord.Erstellung_protokollieren(noteId2);

            assertThat(creationRecord.gesamtzahl()).isEqualTo(new Anzahl(2));
        }

        @Property
        void however_often_notes_are_reported_each_is_counted_once(
                @ForAll @Size(max = 50) List<@IntRange(min = 1, max = 10) Integer> reports) {
            Erstellungsprotokoll record =
                    new Erstellungsprotokoll(
                            new ErstellungsprotokollId(1), new ProtokollierteNotizen(Set.of()));

            List<Erstellung_protokolliert> sent =
                    reports.stream()
                            .map(id -> record.Erstellung_protokollieren(new NotizId(id)))
                            .flatMap(Optional::stream)
                            .collect(Collectors.toList());

            Set<Integer> distinct = new LinkedHashSet<>(reports);
            assertThat(record.gesamtzahl()).isEqualTo(new Anzahl(distinct.size()));
            // An event only for the first report of a note, and it carries the count so far.
            assertThat(sent.size()).isEqualTo(distinct.size());
            for (int i = 0; i < sent.size(); i++) {
                assertThat(sent.get(i)).isEqualTo(new Erstellung_protokolliert(i + 1));
            }
        }

        @Property
        void the_count_does_not_depend_on_the_order_of_the_reports(
                @ForAll @Size(max = 30) List<@IntRange(min = 1, max = 10) Integer> reports) {
            Erstellungsprotokoll forward = fresh();
            Erstellungsprotokoll backward = fresh();

            reports.forEach(id -> forward.Erstellung_protokollieren(new NotizId(id)));
            reports.reversed().forEach(id -> backward.Erstellung_protokollieren(new NotizId(id)));

            assertThat(backward.gesamtzahl()).isEqualTo(forward.gesamtzahl());
            assertThat(backward.erstellteNotizen())
                    .containsExactlyInAnyOrderElementsOf(forward.erstellteNotizen());
        }

        private Erstellungsprotokoll fresh() {
            return new Erstellungsprotokoll(
                    new ErstellungsprotokollId(1), new ProtokollierteNotizen(Set.of()));
        }
    }
}

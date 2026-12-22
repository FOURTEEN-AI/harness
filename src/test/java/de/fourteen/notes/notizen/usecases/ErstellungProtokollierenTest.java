package de.fourteen.notes.notizen.usecases;

import static org.assertj.core.api.Assertions.assertThat;

import de.fourteen.notes.notizen.application.ErstellungProtokollieren;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.events.Erstellung_protokolliert;
import de.fourteen.notes.notizen.invariants.DomainEventsFake;
import de.fourteen.notes.notizen.invariants.InMemoryErstellungsprotokollRepository;
import org.junit.jupiter.api.Test;

class ErstellungProtokollierenTest {

    private final InMemoryErstellungsprotokollRepository protokolle =
            new InMemoryErstellungsprotokollRepository();
    private final DomainEventsFake events = new DomainEventsFake();

    @Test
    void the_changed_record_is_stored_and_the_event_is_sent() {
        new ErstellungProtokollieren(protokolle, events).Erstellung_protokollieren(new NotizId(7));

        assertThat(protokolle.current().erstellteNotizen()).containsExactly(new NotizId(7));
        assertThat(events.published()).containsExactly(new Erstellung_protokolliert(1));
    }
}

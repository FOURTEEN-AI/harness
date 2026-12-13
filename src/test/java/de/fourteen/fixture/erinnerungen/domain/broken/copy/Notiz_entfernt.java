package de.fourteen.fixture.erinnerungen.domain.broken.copy;

import de.fourteen.fixture.erinnerungen.domain.NotizId;
import org.jmolecules.event.annotation.DomainEvent;

/** A copy of the event of Notizen in this context: the gate wants the import of the record. */
@DomainEvent
public record Notiz_entfernt(NotizId id) {}

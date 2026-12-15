package de.fourteen.fixture.auszahlung.events.broken.copy;

import org.jmolecules.event.annotation.DomainEvent;

/**
 * A copy of the event of Leistungsantrag in this context: the gate wants the import of the record.
 */
@DomainEvent
public record Antrag_geprüft(long antragsnummer) {}

package de.fourteen.fixture.auszahlung.domain.broken.copy;

import de.fourteen.fixture.auszahlung.domain.Antragsnummer;
import org.jmolecules.event.annotation.DomainEvent;

/**
 * A copy of the event of Leistungsantrag in this context: the gate wants the import of the record.
 */
@DomainEvent
public record Antrag_geprüft(Antragsnummer antragsnummer) {}

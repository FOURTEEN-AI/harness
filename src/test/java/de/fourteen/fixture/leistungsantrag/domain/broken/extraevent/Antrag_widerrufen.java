package de.fourteen.fixture.leistungsantrag.domain.broken.extraevent;

import de.fourteen.fixture.leistungsantrag.domain.Antragsnummer;
import org.jmolecules.event.annotation.DomainEvent;

/** An event that the port has no publish method for. */
@DomainEvent
public record Antrag_widerrufen(Antragsnummer antragsnummer) {}

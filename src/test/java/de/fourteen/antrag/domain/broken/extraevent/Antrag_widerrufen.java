package de.fourteen.antrag.domain.broken.extraevent;

import de.fourteen.antrag.domain.Antragsnummer;
import org.jmolecules.event.annotation.DomainEvent;

/** An event that the port has no publish method for. */
@DomainEvent
public record Antrag_widerrufen(Antragsnummer antragsnummer) {}

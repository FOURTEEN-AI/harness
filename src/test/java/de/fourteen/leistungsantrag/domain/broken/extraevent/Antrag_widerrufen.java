package de.fourteen.leistungsantrag.domain.broken.extraevent;

import de.fourteen.leistungsantrag.domain.Antragsnummer;
import org.jmolecules.event.annotation.DomainEvent;

/** An event that the port has no publish method for. */
@DomainEvent
public record Antrag_widerrufen(Antragsnummer antragsnummer) {}

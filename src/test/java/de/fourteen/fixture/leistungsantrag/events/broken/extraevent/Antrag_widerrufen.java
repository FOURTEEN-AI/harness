package de.fourteen.fixture.leistungsantrag.events.broken.extraevent;

import org.jmolecules.event.annotation.DomainEvent;

/** An event that the port has no publish method for. */
@DomainEvent
public record Antrag_widerrufen(long antragsnummer) {}

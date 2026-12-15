package de.fourteen.fixture.leistungsantrag.domain.broken.domainevent;

import org.jmolecules.event.annotation.DomainEvent;

/** An event in the domain ring: events belong in the ring events. */
@DomainEvent
public record Antrag_zurückgezogen(long antragsnummer) {}

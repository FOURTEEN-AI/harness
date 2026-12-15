package de.fourteen.fixture.leistungsantrag.events;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Antrag_eingereicht(long antragsnummer) {}

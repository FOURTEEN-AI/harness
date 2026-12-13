package de.fourteen.fixture.leistungsantrag.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Antrag_geprüft(Antragsnummer antragsnummer) {}

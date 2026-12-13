package de.fourteen.antrag.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Antrag_geprüft(Antragsnummer antragsnummer) {}

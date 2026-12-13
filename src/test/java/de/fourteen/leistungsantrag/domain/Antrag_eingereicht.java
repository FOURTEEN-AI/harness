package de.fourteen.leistungsantrag.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Antrag_eingereicht(Antragsnummer antragsnummer) {}

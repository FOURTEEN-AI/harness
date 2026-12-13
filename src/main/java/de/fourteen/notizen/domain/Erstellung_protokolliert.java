package de.fourteen.notizen.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Erstellung_protokolliert(Anzahl gesamt) {}

package de.fourteen.notes.notizen.events;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Erstellung_protokolliert(long gesamt) {}

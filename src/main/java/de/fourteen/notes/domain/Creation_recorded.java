package de.fourteen.notes.domain;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record Creation_recorded(Occurrences total) {}

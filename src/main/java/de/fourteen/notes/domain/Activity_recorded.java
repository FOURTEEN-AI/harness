package de.fourteen.notes.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** A written note was counted. */
@DomainEvent
public record Activity_recorded(Occurrences total) {}

package de.fourteen.notizen.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Notiz wurde entfernt. */
@DomainEvent
public record Notiz_entfernt(NotizId id) {}

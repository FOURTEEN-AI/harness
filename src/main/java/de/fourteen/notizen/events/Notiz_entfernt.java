package de.fourteen.notizen.events;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Notiz wurde entfernt. */
@DomainEvent
public record Notiz_entfernt(long id) {}

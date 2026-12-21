package de.fourteen.notes.notizen.events;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Notiz wurde geschrieben. */
@DomainEvent
public record Notiz_erstellt(long notizId, String text) {}

package de.fourteen.notes.erinnerungen.events;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Erinnerung wurde verworfen. */
@DomainEvent
public record Erinnerung_verworfen(long erinnerungId) {}

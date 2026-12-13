package de.fourteen.notes.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** A note was removed. */
@DomainEvent
public record Note_deleted(NoteId id) {}

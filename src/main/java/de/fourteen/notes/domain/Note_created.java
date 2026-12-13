package de.fourteen.notes.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** A note was written. */
@DomainEvent
public record Note_created(NoteId id, NoteText text) {}

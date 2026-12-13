package de.fourteen.notes.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/** The identity of a note. */
@ValueObject
public record NoteId(long value) {}

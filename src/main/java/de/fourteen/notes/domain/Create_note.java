package de.fourteen.notes.domain;

import org.jmolecules.architecture.cqrs.Command;

/** Write a new note. */
@Command
public record Create_note(NoteText text) {}

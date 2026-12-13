package de.fourteen.notes.domain;

import org.jmolecules.architecture.cqrs.Command;

/** Count a note that was written. */
@Command
public record Record_activity(NoteId note) {}

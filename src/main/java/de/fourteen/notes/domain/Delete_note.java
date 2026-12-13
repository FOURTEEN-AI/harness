package de.fourteen.notes.domain;

import org.jmolecules.architecture.cqrs.Command;

/** Remove a note. */
@Command
public record Delete_note(NoteId id) {}

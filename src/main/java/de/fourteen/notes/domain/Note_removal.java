package de.fourteen.notes.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.Service;

/** Removes a note, which is gone for good. */
@Service
public class Note_removal {

    private final NoteRepository notes;
    private final DomainEvents events;

    public Note_removal(NoteRepository notes, DomainEvents events) {
        this.notes = notes;
        this.events = events;
    }

    @CommandHandler
    public void Delete_note(NoteId id) {
        if (!notes.remove(id)) {
            throw new DomainException(DomainException.Kind.NOT_FOUND, "note not found");
        }
        events.publish(new Note_deleted(id));
    }
}

package de.fourteen.notes.application;

import de.fourteen.notes.domain.Create_note;
import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The use case of {@link Create_note}: a new note. */
@Service
@Transactional
public class CreateNote {

    private final NoteRepository notes;
    private final DomainEvents events;

    public CreateNote(NoteRepository notes, DomainEvents events) {
        this.notes = notes;
        this.events = events;
    }

    public Note execute(Create_note command) {
        NoteId id = notes.nextId();
        Note note = Note.handle(command, id, events);
        notes.add(note);
        return note;
    }
}

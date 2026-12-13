package de.fourteen.notes.application;

import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteRepository;
import de.fourteen.notes.domain.NoteText;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CreateNote {

    private final NoteRepository notes;
    private final DomainEvents events;

    public CreateNote(NoteRepository notes, DomainEvents events) {
        this.notes = notes;
        this.events = events;
    }

    @CommandHandler
    public Note Create_note(NoteText text) {
        NoteId id = notes.nextId();
        Note note = Note.Create_note(text, id, events);
        notes.add(note);
        return note;
    }
}

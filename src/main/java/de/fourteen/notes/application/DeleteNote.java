package de.fourteen.notes.application;

import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.Note_removal;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DeleteNote {

    private final Note_removal removal;

    public DeleteNote(Note_removal removal) {
        this.removal = removal;
    }

    @CommandHandler
    public void Delete_note(NoteId id) {
        removal.Delete_note(id);
    }
}

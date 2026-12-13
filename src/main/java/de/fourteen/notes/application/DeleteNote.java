package de.fourteen.notes.application;

import de.fourteen.notes.domain.Delete_note;
import de.fourteen.notes.domain.Note_removal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The use case of {@link Delete_note}: the note is gone. */
@Service
@Transactional
public class DeleteNote {

    private final Note_removal removal;

    public DeleteNote(Note_removal removal) {
        this.removal = removal;
    }

    public void execute(Delete_note command) {
        removal.handle(command);
    }
}

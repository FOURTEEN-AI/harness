package de.fourteen.notes.application;

import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/** All notes, newest first. A question, not a command: nothing changes and no event is sent. */
@Service
public class ListNotes {

    private final NoteRepository notes;

    public ListNotes(NoteRepository notes) {
        this.notes = notes;
    }

    public List<Note> all() {
        return notes.newestFirst();
    }
}

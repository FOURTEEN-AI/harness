package de.fourteen.notes.acceptance;

import de.fourteen.notes.domain.Note;
import de.fourteen.notes.domain.NoteId;
import de.fourteen.notes.domain.NoteRepository;
import java.util.ArrayList;
import java.util.List;

/** In-memory fake of the port, for the acceptance tests. */
public class InMemoryNoteRepository implements NoteRepository {

    private final List<Note> notes = new ArrayList<>();
    private long nextId = 1;

    @Override
    public List<Note> newestFirst() {
        return notes.reversed();
    }

    @Override
    public NoteId nextId() {
        return new NoteId(nextId++);
    }

    @Override
    public void add(Note note) {
        notes.add(note);
    }

    @Override
    public boolean remove(NoteId id) {
        return notes.removeIf(note -> note.id().equals(id));
    }
}

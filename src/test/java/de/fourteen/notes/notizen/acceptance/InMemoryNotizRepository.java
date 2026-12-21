package de.fourteen.notes.notizen.acceptance;

import de.fourteen.notes.notizen.domain.Notiz;
import de.fourteen.notes.notizen.domain.NotizId;
import de.fourteen.notes.notizen.domain.NotizRepository;
import java.util.ArrayList;
import java.util.List;

/** In-memory fake of the port, for the acceptance tests. */
public class InMemoryNotizRepository implements NotizRepository {

    private final List<Notiz> notizen = new ArrayList<>();
    private long nextId = 1;

    @Override
    public List<Notiz> newestFirst() {
        return notizen.reversed();
    }

    @Override
    public NotizId nextId() {
        return new NotizId(nextId++);
    }

    @Override
    public void add(Notiz note) {
        notizen.add(note);
    }

    @Override
    public boolean remove(NotizId id) {
        return notizen.removeIf(note -> note.id().equals(id));
    }
}

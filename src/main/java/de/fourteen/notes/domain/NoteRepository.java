package de.fourteen.notes.domain;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;

/** Where the notes are kept. */
@Repository
public interface NoteRepository {

    /** All notes, newest first. */
    List<Note> newestFirst();

    /** The identity of the next note. */
    NoteId nextId();

    void add(Note note);

    /** False if there is no note with this id. */
    boolean remove(NoteId id);
}

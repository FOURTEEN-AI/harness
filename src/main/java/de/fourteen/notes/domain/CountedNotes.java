package de.fourteen.notes.domain;

import java.util.HashSet;
import java.util.Set;
import org.jmolecules.ddd.annotation.ValueObject;

/** The notes that were counted. A note counts once. */
@ValueObject
public record CountedNotes(Set<NoteId> notes) {

    public CountedNotes {
        notes = Set.copyOf(notes);
    }

    public boolean contains(NoteId note) {
        return notes.contains(note);
    }

    public CountedNotes with(NoteId note) {
        Set<NoteId> all = new HashSet<>(notes);
        all.add(note);
        return new CountedNotes(all);
    }

    public Occurrences total() {
        return new Occurrences(notes.size());
    }
}

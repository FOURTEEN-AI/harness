package de.fourteen.notes.domain;

import java.util.HashSet;
import java.util.Set;
import org.jmolecules.ddd.annotation.ValueObject;

@ValueObject
public record RecordedNotes(Set<NoteId> notes) {

    public RecordedNotes {
        notes = Set.copyOf(notes);
    }

    public boolean contains(NoteId note) {
        return notes.contains(note);
    }

    public RecordedNotes with(NoteId note) {
        Set<NoteId> all = new HashSet<>(notes);
        all.add(note);
        return new RecordedNotes(all);
    }

    public Occurrences total() {
        return new Occurrences(notes.size());
    }
}

package de.fourteen.notes.domain;

import java.util.Collection;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public class Creation_record {

    @Identity private CreationRecordId id;
    private RecordedNotes recordedNotes;

    public Creation_record(CreationRecordId id, RecordedNotes counted) {
        this.id = id;
        this.recordedNotes = counted;
    }

    @CommandHandler
    public void Record_creation(NoteId note, DomainEvents events) {
        if (recordedNotes.contains(note)) {
            return;
        }
        recordedNotes = recordedNotes.with(note);
        events.publish(new Creation_recorded(recordedNotes.total()));
    }

    public CreationRecordId id() {
        return id;
    }

    public Occurrences totalOccurrences() {
        return recordedNotes.total();
    }

    public Collection<NoteId> createdNotes() {
        return recordedNotes.notes();
    }
}

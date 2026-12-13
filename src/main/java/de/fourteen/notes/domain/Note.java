package de.fourteen.notes.domain;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public class Note {

    @Identity private NoteId id;
    private NoteText text;
    private OffsetDateTime createdAt;

    public Note(NoteId id, NoteText text, OffsetDateTime createdAt) {
        this.id = id;
        this.text = text;
        this.createdAt = createdAt;
    }

    @CommandHandler
    public static Note Create_note(NoteText text, NoteId id, DomainEvents events) {
        events.publish(new Note_created(id, text));
        return new Note(id, text, OffsetDateTime.now(ZoneOffset.UTC));
    }

    public NoteId id() {
        return id;
    }

    public NoteText text() {
        return text;
    }

    public OffsetDateTime createdAt() {
        return createdAt;
    }
}

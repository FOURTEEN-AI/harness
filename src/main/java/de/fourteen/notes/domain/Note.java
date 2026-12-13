package de.fourteen.notes.domain;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

@AggregateRoot
public record Note(@Identity NoteId id, NoteText text, OffsetDateTime createdAt) {

    /** Writes a note. The identity comes from the repository, which hands out the next one. */
    @CommandHandler
    public static Note handle(Create_note command, NoteId id, DomainEvents events) {
        events.publish(new Note_created(id, command.text()));
        return new Note(id, command.text(), OffsetDateTime.now(ZoneOffset.UTC));
    }
}

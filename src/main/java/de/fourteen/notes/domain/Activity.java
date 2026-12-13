package de.fourteen.notes.domain;

import org.jmolecules.architecture.cqrs.CommandHandler;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Identity;

/** The notes that were written and counted. A note counts once, however often it is reported. */
@AggregateRoot
public record Activity(@Identity ActivityId id, CountedNotes counted) {

    /** The state after the note was counted; the same state if it was counted before. */
    @CommandHandler
    public Activity handle(Record_activity command, DomainEvents events) {
        if (counted.contains(command.note())) {
            return this;
        }
        CountedNotes next = counted.with(command.note());
        events.publish(new Activity_recorded(next.total()));
        return new Activity(id, next);
    }
}

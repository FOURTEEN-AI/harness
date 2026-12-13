package de.fourteen.notes.application;

import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.domain.Record_activity;
import org.jmolecules.event.annotation.DomainEventHandler;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Every written note is counted. Delivered at least once; the count takes a note once. */
@Component
public class Record_created_notes {

    private final RecordActivity activity;

    public Record_created_notes(RecordActivity activity) {
        this.activity = activity;
    }

    @DomainEventHandler
    @ApplicationModuleListener
    public void on(Note_created event) {
        activity.execute(new Record_activity(event.id()));
    }
}

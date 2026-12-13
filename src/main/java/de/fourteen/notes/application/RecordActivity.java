package de.fourteen.notes.application;

import de.fourteen.notes.domain.Activity;
import de.fourteen.notes.domain.ActivityRepository;
import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.Record_activity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The use case of {@link Record_activity}: the note is counted. */
@Service
@Transactional
public class RecordActivity {

    private final ActivityRepository activities;
    private final DomainEvents events;

    public RecordActivity(ActivityRepository activities, DomainEvents events) {
        this.activities = activities;
        this.events = events;
    }

    public void execute(Record_activity command) {
        Activity activity = activities.current();
        activities.save(activity.handle(command, events));
    }
}

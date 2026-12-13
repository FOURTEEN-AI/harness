package de.fourteen.notes.invariants;

import de.fourteen.notes.domain.Creation_recorded;
import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.domain.Note_deleted;
import java.util.ArrayList;
import java.util.List;

public class DomainEventsFake implements DomainEvents {

    private final List<Object> published = new ArrayList<>();

    public List<Object> published() {
        return published;
    }

    @Override
    public void publish(Note_created event) {
        published.add(event);
    }

    @Override
    public void publish(Note_deleted event) {
        published.add(event);
    }

    @Override
    public void publish(Creation_recorded event) {
        published.add(event);
    }
}

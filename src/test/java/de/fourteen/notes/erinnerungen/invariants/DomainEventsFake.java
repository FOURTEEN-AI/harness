package de.fourteen.notes.erinnerungen.invariants;

import de.fourteen.notes.erinnerungen.application.DomainEvents;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import java.util.ArrayList;
import java.util.List;

public class DomainEventsFake implements DomainEvents {

    final List<Object> published = new ArrayList<>();

    public List<Object> published() {
        return published;
    }

    @Override
    public void publish(Erinnerung_geplant event) {
        published.add(event);
    }

    @Override
    public void publish(Erinnerung_verworfen event) {
        published.add(event);
    }
}

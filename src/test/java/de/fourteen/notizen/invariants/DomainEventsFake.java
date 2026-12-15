package de.fourteen.notizen.invariants;

import de.fourteen.notizen.application.DomainEvents;
import de.fourteen.notizen.events.Erstellung_protokolliert;
import de.fourteen.notizen.events.Notiz_entfernt;
import de.fourteen.notizen.events.Notiz_erstellt;
import java.util.ArrayList;
import java.util.List;

public class DomainEventsFake implements DomainEvents {

    private final List<Object> published = new ArrayList<>();

    public List<Object> published() {
        return published;
    }

    @Override
    public void publish(Notiz_erstellt event) {
        published.add(event);
    }

    @Override
    public void publish(Notiz_entfernt event) {
        published.add(event);
    }

    @Override
    public void publish(Erstellung_protokolliert event) {
        published.add(event);
    }
}

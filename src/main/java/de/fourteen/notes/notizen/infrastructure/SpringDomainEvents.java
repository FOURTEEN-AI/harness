package de.fourteen.notes.notizen.infrastructure;

import de.fourteen.notes.notizen.application.DomainEvents;
import de.fourteen.notes.notizen.events.Erstellung_protokolliert;
import de.fourteen.notes.notizen.events.Notiz_entfernt;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Veröffentlicht in der laufenden Transaktion. Spring Modulith hält das Event zusammen mit dem
 * Zustand in der Outbox und stellt es nach dem Commit mindestens einmal zu. Ein Rollback nimmt das
 * Event mit.
 */
@SecondaryAdapter
@Component
class SpringDomainEvents implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    SpringDomainEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Notiz_erstellt event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Notiz_entfernt event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Erstellung_protokolliert event) {
        publisher.publishEvent(event);
    }
}

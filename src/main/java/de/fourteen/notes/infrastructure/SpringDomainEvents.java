package de.fourteen.notes.infrastructure;

import de.fourteen.notes.domain.Creation_recorded;
import de.fourteen.notes.domain.DomainEvents;
import de.fourteen.notes.domain.Note_created;
import de.fourteen.notes.domain.Note_deleted;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publishes in the running transaction. Spring Modulith keeps the event in the outbox with the
 * state, and delivers it after the commit, at least once. A rollback takes the event with it.
 */
@SecondaryAdapter
@Component
class SpringDomainEvents implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    SpringDomainEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Note_created event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Note_deleted event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Creation_recorded event) {
        publisher.publishEvent(event);
    }
}

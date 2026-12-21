package de.fourteen.notes.erinnerungen.infrastructure;

import de.fourteen.notes.erinnerungen.application.DomainEvents;
import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Veröffentlicht in der laufenden Transaktion; Spring Modulith hält das Event in der Outbox. */
@SecondaryAdapter
@Component("erinnerungenDomainEvents")
class SpringDomainEvents implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    SpringDomainEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Erinnerung_geplant event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Erinnerung_verworfen event) {
        publisher.publishEvent(event);
    }
}

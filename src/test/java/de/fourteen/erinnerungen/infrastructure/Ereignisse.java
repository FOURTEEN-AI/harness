package de.fourteen.erinnerungen.infrastructure;

import de.fourteen.erinnerungen.domain.DomainEvents;
import de.fourteen.erinnerungen.domain.Erinnerung_geplant;
import de.fourteen.erinnerungen.domain.Erinnerung_verworfen;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;

@SecondaryAdapter
public class Ereignisse implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    public Ereignisse(ApplicationEventPublisher publisher) {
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

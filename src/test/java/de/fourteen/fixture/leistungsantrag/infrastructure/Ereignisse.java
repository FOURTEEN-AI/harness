package de.fourteen.fixture.leistungsantrag.infrastructure;

import de.fourteen.fixture.leistungsantrag.application.DomainEvents;
import de.fourteen.fixture.leistungsantrag.events.Antrag_eingereicht;
import de.fourteen.fixture.leistungsantrag.events.Antrag_geprüft;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;

@SecondaryAdapter
public class Ereignisse implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    public Ereignisse(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Antrag_eingereicht event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(Antrag_geprüft event) {
        publisher.publishEvent(event);
    }
}

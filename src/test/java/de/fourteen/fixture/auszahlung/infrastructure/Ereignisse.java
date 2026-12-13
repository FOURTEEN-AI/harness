package de.fourteen.fixture.auszahlung.infrastructure;

import de.fourteen.fixture.auszahlung.application.DomainEvents;
import de.fourteen.fixture.auszahlung.domain.Zahlung_vorgemerkt;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.context.ApplicationEventPublisher;

@SecondaryAdapter
public class Ereignisse implements DomainEvents {

    private final ApplicationEventPublisher publisher;

    public Ereignisse(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(Zahlung_vorgemerkt event) {
        publisher.publishEvent(event);
    }
}

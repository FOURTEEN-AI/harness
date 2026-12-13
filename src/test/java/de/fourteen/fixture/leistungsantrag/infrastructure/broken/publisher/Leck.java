package de.fourteen.fixture.leistungsantrag.infrastructure.broken.publisher;

import org.springframework.context.ApplicationEventPublisher;

/** Uses the publisher of Spring, not the port. */
public class Leck {

    private final ApplicationEventPublisher publisher;

    public Leck(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void sende(Object ereignis) {
        publisher.publishEvent(ereignis);
    }
}

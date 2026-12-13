package de.fourteen.fixture.erinnerungen.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Erinnerung_geplant event);

    void publish(Erinnerung_verworfen event);
}

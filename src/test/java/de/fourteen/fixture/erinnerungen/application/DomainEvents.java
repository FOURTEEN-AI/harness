package de.fourteen.fixture.erinnerungen.application;

import de.fourteen.fixture.erinnerungen.domain.Erinnerung_geplant;
import de.fourteen.fixture.erinnerungen.domain.Erinnerung_verworfen;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Erinnerung_geplant event);

    void publish(Erinnerung_verworfen event);
}

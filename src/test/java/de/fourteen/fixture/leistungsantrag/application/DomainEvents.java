package de.fourteen.fixture.leistungsantrag.application;

import de.fourteen.fixture.leistungsantrag.domain.Antrag_eingereicht;
import de.fourteen.fixture.leistungsantrag.domain.Antrag_geprüft;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Antrag_eingereicht event);

    void publish(Antrag_geprüft event);
}

package de.fourteen.fixture.leistungsantrag.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Antrag_eingereicht event);

    void publish(Antrag_geprüft event);
}

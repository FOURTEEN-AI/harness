package de.fourteen.antrag.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Antrag_eingereicht event);

    void publish(Antrag_geprüft event);
}

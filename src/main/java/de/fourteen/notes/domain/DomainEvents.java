package de.fourteen.notes.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Note_created event);

    void publish(Note_deleted event);

    void publish(Creation_recorded event);
}

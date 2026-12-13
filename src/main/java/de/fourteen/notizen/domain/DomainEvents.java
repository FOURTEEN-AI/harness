package de.fourteen.notizen.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

@SecondaryPort
public interface DomainEvents {

    void publish(Notiz_erstellt event);

    void publish(Notiz_entfernt event);

    void publish(Erstellung_protokolliert event);
}

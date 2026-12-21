package de.fourteen.notes.notizen.application;

import de.fourteen.notes.notizen.events.Erstellung_protokolliert;
import de.fourteen.notes.notizen.events.Notiz_entfernt;
import de.fourteen.notes.notizen.events.Notiz_erstellt;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/** The deciders return their events; the application service sends them through this port. */
@SecondaryPort
public interface DomainEvents {

    void publish(Notiz_erstellt event);

    void publish(Notiz_entfernt event);

    void publish(Erstellung_protokolliert event);
}

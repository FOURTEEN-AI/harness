package de.fourteen.notes.erinnerungen.application;

import de.fourteen.notes.erinnerungen.events.Erinnerung_geplant;
import de.fourteen.notes.erinnerungen.events.Erinnerung_verworfen;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/** The deciders return their events; the application service sends them through this port. */
@SecondaryPort
public interface DomainEvents {

    void publish(Erinnerung_geplant event);

    void publish(Erinnerung_verworfen event);
}

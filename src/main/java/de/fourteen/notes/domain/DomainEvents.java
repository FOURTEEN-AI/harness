package de.fourteen.notes.domain;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

/**
 * Where the domain announces what happened. One method for every event, none for a supertype, so
 * the call tells which event a decider sends. The adapter delivers it after the commit, at least
 * once.
 */
@SecondaryPort
public interface DomainEvents {

    void publish(Note_created event);

    void publish(Note_deleted event);

    void publish(Activity_recorded event);
}

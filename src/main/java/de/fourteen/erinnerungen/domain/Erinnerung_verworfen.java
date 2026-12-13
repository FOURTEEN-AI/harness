package de.fourteen.erinnerungen.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Erinnerung wurde verworfen. */
@DomainEvent
public record Erinnerung_verworfen(ErinnerungId erinnerungId) {}

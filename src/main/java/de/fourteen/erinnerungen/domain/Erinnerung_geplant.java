package de.fourteen.erinnerungen.domain;

import org.jmolecules.event.annotation.DomainEvent;

/** Eine Erinnerung an eine Notiz wurde für einen Zeitpunkt geplant. */
@DomainEvent
public record Erinnerung_geplant(ErinnerungId erinnerungId, Erinnerungsziel ziel) {}
